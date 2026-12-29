package io.github.kenkanike.meteor.api.ai;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import tools.jackson.databind.json.JsonMapper;

/**
 * A local stand-in for an OpenAI-compatible chat API. Each path prefix is one provider; replies are queued per
 * provider, and an empty queue answers 503 or the failure set with {@link #fail}.
 */
public final class FakeAiServer implements AutoCloseable {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpServer server;
    private record Failure(int status, String body) {
    }

    private final Map<String, ConcurrentLinkedQueue<String>> replies = new ConcurrentHashMap<>();
    private final Map<String, Failure> failures = new ConcurrentHashMap<>();
    public final List<String> prompts = new CopyOnWriteArrayList<>();
    public final List<String> paths = new CopyOnWriteArrayList<>();
    public final List<String> authorizations = new CopyOnWriteArrayList<>();

    public FakeAiServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    public String baseUrl(String provider) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/" + provider + "/v1";
    }

    public void reply(String provider, String content) {
        replies.computeIfAbsent(provider, p -> new ConcurrentLinkedQueue<>()).add(content);
    }

    /** Sets how a provider answers when no reply is queued. */
    public void fail(String provider, int status, String body) {
        failures.put(provider, new Failure(status, body));
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        paths.add(path);
        authorizations.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
        prompts.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        String provider = path.split("/")[1];
        String content = replies.getOrDefault(provider, new ConcurrentLinkedQueue<>()).poll();
        if (content == null) {
            Failure failure = failures.getOrDefault(provider,
                    new Failure(503, "{\"error\":{\"message\":\"unavailable\"}}"));
            send(exchange, failure.status(), failure.body());
            return;
        }
        String body = JSON.writeValueAsString(Map.of(
                "id", "chatcmpl-1", "object", "chat.completion", "created", 1, "model", provider + "-model",
                "choices", List.of(Map.of("index", 0, "finish_reason", "stop",
                        "message", Map.of("role", "assistant", "content", content))),
                "usage", Map.of("prompt_tokens", 10, "completion_tokens", 5, "total_tokens", 15)));
        send(exchange, 200, body);
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
