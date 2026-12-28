package io.github.kenkanike.meteor.api.target;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Reads {@code https://<host>/.well-known/meteor-challenge.txt}. Redirects are never followed.
 */
@Component
public class FileChallengeSource implements ChallengeSource {

    /** Path of the file users publish. */
    public static final String PATH = "/.well-known/meteor-challenge.txt";

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Override
    public VerificationMethod method() {
        return VerificationMethod.FILE;
    }

    @Override
    public List<String> read(String host) {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://" + host + PATH))
                .timeout(Duration.ofSeconds(5))
                .header("User-Agent", "Meteor ownership check")
                .GET()
                .build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                return List.of();
            }
            return response.body().lines().map(String::strip).filter(line -> !line.isEmpty()).limit(5).toList();
        } catch (IOException e) {
            return List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }
}
