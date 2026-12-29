package io.github.kenkanike.meteor.runner.connect;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.kenkanike.meteor.core.manifest.ContentHash;
import io.github.kenkanike.meteor.core.manifest.Ed25519Keys;
import io.github.kenkanike.meteor.core.manifest.ManifestSigner;
import io.github.kenkanike.meteor.core.manifest.RunManifest;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A fake Meteor api on localhost, plus a target to load, for runner tests.
 */
final class StubApi implements AutoCloseable {

    static final String TOKEN = "mtr_" + "a".repeat(43);

    final KeyPair keys = Ed25519Keys.generate();
    final ManifestSigner signer = new ManifestSigner(keys.getPrivate());
    final ConcurrentLinkedQueue<String> jobs = new ConcurrentLinkedQueue<>();
    final List<String> statuses = new CopyOnWriteArrayList<>();
    final AtomicInteger metricBatches = new AtomicInteger();
    final AtomicInteger targetHits = new AtomicInteger();
    volatile boolean askToStop;
    /** How many runner calls answer 503 before the api is awake. */
    final AtomicInteger asleepFor = new AtomicInteger();
    private final HttpServer server;

    StubApi() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/target", exchange -> {
            targetHits.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        // Like the real api, which reads any token sent here as a Clerk token and refuses a runner's.
        server.createContext("/.well-known/meteor-keys", exchange -> respond(exchange,
                exchange.getRequestHeaders().containsKey("Authorization") ? 401 : 200,
                "{\"keys\":[{\"kty\":\"OKP\",\"crv\":\"Ed25519\",\"x\":\"" + Ed25519Keys.toJwkX(keys.getPublic()) + "\"}]}"));
        server.createContext("/api/v1/runner/", this::runnerApi);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
    }

    private void runnerApi(HttpExchange exchange) throws IOException {
        if (!("Bearer " + TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
            respond(exchange, 401, "{}");
            return;
        }
        if (asleepFor.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
            respond(exchange, 503, "{}");
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        if (path.endsWith("/whoami")) {
            respond(exchange, 200, "{\"runnerId\":\"" + UUID.randomUUID() + "\"}");
        } else if (path.endsWith("/jobs/next")) {
            String job = jobs.poll();
            if (job == null) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
            } else {
                respond(exchange, 200, job);
            }
        } else if (path.endsWith("/status")) {
            statuses.add(ApiClient.JSON.readTree(body).get("state").asString());
            respond(exchange, 200, "{\"stop\":" + askToStop + "}");
        } else if (path.endsWith("/stop")) {
            respond(exchange, 200, "{\"stop\":" + askToStop + "}");
        } else if (path.endsWith("/metrics")) {
            metricBatches.incrementAndGet();
            respond(exchange, 200, "{\"stop\":" + askToStop + "}");
        } else {
            respond(exchange, 404, "{}");
        }
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    URI base() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    String targetUrl() {
        return base() + "/target";
    }

    String plan(int users, int holdSeconds) {
        return """
                {"name": "Stub", "load": {"users": %d, "rampUpSeconds": 0, "holdSeconds": %d},
                 "scenarios": [{"name": "s", "weight": 1, "steps": [
                   {"name": "Target", "method": "GET", "url": "%s", "thinkTimeMs": 100}]}],
                 "criteria": []}
                """.formatted(users, holdSeconds, targetUrl());
    }

    ApiClient.Job job(UUID runId, String kind, String content, Set<String> hosts) {
        long now = Instant.now().getEpochSecond();
        RunManifest manifest = new RunManifest(runId.toString(), "user", hosts, RunCaps.HOSTED,
                ContentHash.of(content), now, now + 3600);
        return new ApiClient.Job(runId, kind, content, signer.sign(manifest));
    }

    void queue(ApiClient.Job job) {
        jobs.add(ApiClient.JSON.writeValueAsString(Map.of(
                "runId", job.runId().toString(), "kind", job.kind(), "content", job.content(), "manifest", job.manifest())));
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
