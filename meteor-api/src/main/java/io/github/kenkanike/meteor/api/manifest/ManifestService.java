package io.github.kenkanike.meteor.api.manifest;

import io.github.kenkanike.meteor.core.manifest.ContentHash;
import io.github.kenkanike.meteor.core.manifest.RunManifest;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues the signed manifest that tells a runner what one run may do.
 */
@Service
public class ManifestService {

    /** How long a manifest stays valid after the runner claims the run. */
    public static final Duration VALID_FOR = Duration.ofHours(1);

    private final ManifestKeys keys;
    private final StoredManifestRepository manifests;
    private final Clock clock;

    public ManifestService(ManifestKeys keys, StoredManifestRepository manifests, Clock clock) {
        this.keys = keys;
        this.manifests = manifests;
        this.clock = clock;
    }

    /**
     * Signs and stores a manifest for a run.
     *
     * @param runId the run
     * @param userId the owner
     * @param hosts hosts the run may reach
     * @param caps limits for the run
     * @param content plan JSON or {@code .jmx} XML the runner will receive
     * @return the compact JWS
     */
    @Transactional
    public String issue(UUID runId, UUID userId, Set<String> hosts, RunCaps caps, String content) {
        Instant now = Instant.now(clock);
        Instant expires = now.plus(VALID_FOR);
        RunManifest manifest = new RunManifest(runId.toString(), userId.toString(), hosts, caps,
                ContentHash.of(content), now.getEpochSecond(), expires.getEpochSecond());
        String jws = keys.signer().sign(manifest);
        manifests.save(new StoredManifest(runId, String.join(",", new TreeSet<>(hosts)), jws, expires));
        return jws;
    }
}
