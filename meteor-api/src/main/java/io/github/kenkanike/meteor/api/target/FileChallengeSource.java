package io.github.kenkanike.meteor.api.target;

import io.github.kenkanike.meteor.api.net.PublicHostGuard;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Reads {@code https://<host>/.well-known/meteor-challenge.txt} safely.
 *
 * <p>Only HTTPS on port 443, only hosts whose addresses are all public, no redirects, a 5-second timeout and at most
 * 1 KB of body. Anything else counts as "not found".
 */
@Component
public class FileChallengeSource implements ChallengeSource {

    /** Path of the file users publish. */
    public static final String PATH = "/.well-known/meteor-challenge.txt";

    /** Most bytes read from the file. */
    static final int MAX_BYTES = 1024;

    private final PublicHostGuard guard;
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public FileChallengeSource(PublicHostGuard guard) {
        this.guard = guard;
    }

    @Override
    public VerificationMethod method() {
        return VerificationMethod.FILE;
    }

    @Override
    public List<String> read(String host) {
        try {
            guard.requirePublic(host);
        } catch (PublicHostGuard.BlockedHostException e) {
            return List.of();
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://" + host + PATH))
                .timeout(Duration.ofSeconds(5))
                .header("User-Agent", "Meteor ownership check")
                .GET()
                .build();
        try {
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() != 200) {
                    return List.of();
                }
                return parse(body.readNBytes(MAX_BYTES));
            }
        } catch (IOException e) {
            return List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }

    static List<String> parse(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8).lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .limit(5)
                .toList();
    }
}
