package io.github.kenkanike.meteor.core.plan;

import java.net.URI;
import java.util.Map;

/**
 * One HTTP request inside a scenario.
 *
 * @param name label used for this request in results and reports
 * @param method HTTP method
 * @param url absolute http or https URL
 * @param headers request headers, may be empty
 * @param body request body, or {@code null} for none
 * @param thinkTimeMs pause after this request, in milliseconds, to mimic a real user
 */
public record Step(String name, HttpMethod method, URI url, Map<String, String> headers, String body, int thinkTimeMs) {

    /** Longest think time a step may ask for: 60 seconds. */
    public static final int MAX_THINK_TIME_MS = 60_000;

    public Step {
        if (name == null || name.isBlank()) {
            throw new PlanValidationException("step name must not be blank");
        }
        if (method == null) {
            throw new PlanValidationException("step '" + name + "' needs an HTTP method");
        }
        if (url == null || !url.isAbsolute() || url.getHost() == null) {
            throw new PlanValidationException("step '" + name + "' needs an absolute URL with a host");
        }
        String scheme = url.getScheme().toLowerCase();
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new PlanValidationException("step '" + name + "' must use http or https");
        }
        if (thinkTimeMs < 0 || thinkTimeMs > MAX_THINK_TIME_MS) {
            throw new PlanValidationException("step '" + name + "' think time must be between 0 and " + MAX_THINK_TIME_MS + " ms");
        }
        headers = headers == null ? Map.of() : Map.copyOf(headers);
    }

    /**
     * Returns the lower-case host this step sends requests to.
     *
     * @return the target host
     */
    public String host() {
        return url.getHost().toLowerCase();
    }
}
