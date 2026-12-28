package io.github.kenkanike.meteor.core.manifest;

import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.util.Set;

/**
 * What a runner is allowed to do for one run, signed by the api.
 *
 * @param runId the run
 * @param userId the account that started it
 * @param hosts hosts the runner may send requests to
 * @param caps limits the runner must enforce
 * @param contentSha256 SHA-256 of the plan JSON or {@code .jmx} XML, so the test can't be swapped
 * @param issuedAt when the api signed it, as Unix seconds
 * @param expiresAt when it stops being valid, as Unix seconds
 */
public record RunManifest(String runId, String userId, Set<String> hosts, RunCaps caps, String contentSha256,
                          long issuedAt, long expiresAt) {

    public RunManifest {
        hosts = Set.copyOf(hosts);
        if (expiresAt <= issuedAt) {
            throw new IllegalArgumentException("a manifest must expire after it is issued");
        }
    }
}
