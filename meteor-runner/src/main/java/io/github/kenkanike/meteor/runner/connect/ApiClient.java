package io.github.kenkanike.meteor.runner.connect;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Talks to the Meteor api on the runner's behalf. Every call is outgoing, so the user opens no ports.
 */
public class ApiClient {

    static final JsonMapper JSON = JsonMapper.builder().build();

    private final URI base;
    private final String token;
    private final String version;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public ApiClient(URI base, String token, String version) {
        this(base, token, version, false);
    }

    /**
     * Creates a client.
     *
     * @param privateNetwork allow plain HTTP to any host, for an api on the same private network such as Docker
     *                       Compose; never use it across the internet
     */
    public ApiClient(URI base, String token, String version, boolean privateNetwork) {
        boolean plainHttpAllowed = "http".equals(base.getScheme()) && (privateNetwork || isLocal(base));
        if (!"https".equals(base.getScheme()) && !plainHttpAllowed) {
            throw new IllegalArgumentException("the api address must use https");
        }
        this.base = base;
        this.token = token;
        this.version = version;
    }

    private static boolean isLocal(URI uri) {
        String host = uri.getHost();
        return "http".equals(uri.getScheme()) && ("localhost".equals(host) || "127.0.0.1".equals(host));
    }

    /**
     * Checks the token and returns this runner's id.
     *
     * @return runner id
     */
    public UUID whoami() throws IOException, InterruptedException {
        JsonNode body = JSON.readTree(send(get("/api/v1/runner/whoami", Duration.ofSeconds(15))).body());
        return UUID.fromString(body.get("runnerId").asString());
    }

    /**
     * Fetches the public key that signs manifests. The key is public and served outside the runner's own paths, where
     * the api accepts only Clerk tokens, so the pairing token stays out of this call.
     *
     * @return the JWK {@code x} value
     */
    public String manifestKey() throws IOException, InterruptedException {
        JsonNode body = JSON.readTree(send(plain("/.well-known/meteor-keys", Duration.ofSeconds(15)).GET().build()).body());
        return body.get("keys").get(0).get("x").asString();
    }

    /**
     * Waits for the next job.
     *
     * @return the job, or empty when none arrived during the long poll
     */
    public Optional<Job> nextJob() throws IOException, InterruptedException {
        HttpResponse<String> response = send(get("/api/v1/runner/jobs/next", Duration.ofSeconds(40)));
        if (response.statusCode() == 204) {
            return Optional.empty();
        }
        return Optional.of(JSON.readValue(response.body(), Job.class));
    }

    /**
     * Reports a run's state.
     *
     * @param runId the run
     * @param state RUNNING, FINISHED or FAILED
     * @param detail optional reason
     * @return whether the api wants the run stopped
     */
    public boolean reportStatus(UUID runId, String state, String detail) throws IOException, InterruptedException {
        String body = JSON.writeValueAsString(new Status(state, detail));
        return JSON.readTree(send(post("/api/v1/runner/runs/" + runId + "/status", body)).body()).get("stop").asBoolean();
    }

    /**
     * Asks whether a run should stop, for transports whose sends carry no reply.
     *
     * @param runId the run
     * @return true when the api wants the run stopped
     */
    public boolean shouldStop(UUID runId) throws IOException, InterruptedException {
        return JSON.readTree(send(get("/api/v1/runner/runs/" + runId + "/stop", Duration.ofSeconds(15))).body())
                .get("stop").asBoolean();
    }

    /**
     * Sends a batch of per-second rows.
     *
     * @param runId the run
     * @param rows rows for one or more seconds
     * @return whether the api wants the run stopped
     */
    public boolean sendMetrics(UUID runId, List<SecondMetrics> rows) throws IOException, InterruptedException {
        String body = JSON.writeValueAsString(rows);
        return JSON.readTree(send(post("/api/v1/runner/runs/" + runId + "/metrics", body)).body()).get("stop").asBoolean();
    }

    private HttpRequest get(String path, Duration timeout) {
        return builder(path, timeout).GET().build();
    }

    private HttpRequest post(String path, String json) {
        return builder(path, Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
    }

    private HttpRequest.Builder builder(String path, Duration timeout) {
        return plain(path, timeout).header("Authorization", "Bearer " + token);
    }

    private HttpRequest.Builder plain(String path, Duration timeout) {
        return HttpRequest.newBuilder(base.resolve(path))
                .timeout(timeout)
                .header("X-Meteor-Runner-Version", version)
                .header("User-Agent", "Meteor runner/" + version);
    }

    private HttpResponse<String> send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401) {
            throw new TokenRefusedException();
        }
        if (response.statusCode() >= 400) {
            throw new IOException("the api answered " + response.statusCode() + " for " + request.uri().getPath());
        }
        return response;
    }

    /**
     * A job from the api.
     *
     * @param runId the run
     * @param kind PLAN or JMX
     * @param content plan JSON or {@code .jmx} XML
     * @param manifest signed manifest
     */
    public record Job(UUID runId, String kind, String content, String manifest) {
    }

    record Status(String state, String detail) {
    }
}
