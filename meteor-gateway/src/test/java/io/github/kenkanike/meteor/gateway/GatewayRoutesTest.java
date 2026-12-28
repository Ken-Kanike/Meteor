package io.github.kenkanike.meteor.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutesTest {

    static final AtomicReference<String> API_REQUEST_ID = new AtomicReference<>();
    static final HttpServer API = server("api", API_REQUEST_ID);
    static final HttpServer WEB = server("web", new AtomicReference<>());

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
        registry.add("METEOR_API_URI", () -> "http://127.0.0.1:" + API.getAddress().getPort());
        registry.add("METEOR_WEB_URI", () -> "http://127.0.0.1:" + WEB.getAddress().getPort());
    }

    @Autowired
    Environment env;

    private final HttpClient http = HttpClient.newHttpClient();

    @AfterAll
    static void stop() {
        API.stop(0);
        WEB.stop(0);
    }

    private HttpResponse<String> get(String path, String requestId) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + env.getProperty("local.server.port") + path));
        if (requestId != null) {
            request.header(RequestIdFilter.HEADER, requestId);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void sendsApiPathsToTheApiAndEverythingElseToTheWebApp() throws Exception {
        assertThat(get("/api/v1/me", null).body()).isEqualTo("api");
        assertThat(get("/.well-known/meteor-keys", null).body()).isEqualTo("api");
        assertThat(get("/runs/123", null).body()).isEqualTo("web");
    }

    @Test
    void addsARequestIdAndPassesItOn() throws Exception {
        HttpResponse<String> response = get("/api/v1/me", null);

        String id = response.headers().firstValue(RequestIdFilter.HEADER).orElseThrow();
        assertThat(id).hasSize(36);
        assertThat(API_REQUEST_ID.get()).isEqualTo(id);
        assertThat(response.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
    }

    @Test
    void keepsASafeIncomingRequestIdAndReplacesAnUnsafeOne() throws Exception {
        assertThat(get("/api/v1/me", "abc12345-run").headers().firstValue(RequestIdFilter.HEADER))
                .contains("abc12345-run");
        assertThat(get("/api/v1/me", "bad id with spaces").headers().firstValue(RequestIdFilter.HEADER).orElseThrow())
                .doesNotContain(" ");
    }

    private static HttpServer server(String name, AtomicReference<String> requestId) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                requestId.set(exchange.getRequestHeaders().getFirst(RequestIdFilter.HEADER));
                byte[] body = name.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
