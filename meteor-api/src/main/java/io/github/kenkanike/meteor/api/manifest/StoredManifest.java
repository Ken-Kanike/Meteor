package io.github.kenkanike.meteor.api.manifest;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * The signed manifest a runner received for a run, kept for the audit trail.
 */
@Entity
@Table(name = "run_manifest")
public class StoredManifest {

    @Id
    @Column(name = "run_id")
    private UUID runId;

    @Column(nullable = false)
    private String hosts;

    @Column(name = "signed_jws", nullable = false)
    private String signedJws;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected StoredManifest() {
    }

    public StoredManifest(UUID runId, String hosts, String signedJws, Instant expiresAt) {
        this.runId = runId;
        this.hosts = hosts;
        this.signedJws = signedJws;
        this.expiresAt = expiresAt;
    }

    public UUID getRunId() {
        return runId;
    }

    public String getHosts() {
        return hosts;
    }

    public String getSignedJws() {
        return signedJws;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
