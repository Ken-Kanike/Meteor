package io.github.kenkanike.meteor.api.target;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A host a user wants to load test, and the state of their proof that they own it.
 */
@Entity
@Table(name = "target")
public class Target {

    /** How long a successful check lasts before the host must be checked again. */
    public static final Duration VALID_FOR = Duration.ofDays(30);

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private String host;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationMethod method;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "challenge_hash", nullable = false)
    private String challengeHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TargetStatus status;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Target() {
    }

    public Target(UUID userId, String host, VerificationMethod method, String challengeHash, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.host = host;
        this.method = method;
        this.challengeHash = challengeHash;
        this.status = TargetStatus.PENDING;
        this.createdAt = now;
    }

    void markVerified(Instant now) {
        status = TargetStatus.VERIFIED;
        verifiedAt = now;
        expiresAt = now.plus(VALID_FOR);
        lastCheckedAt = now;
    }

    void markFailed(Instant now) {
        status = TargetStatus.FAILED;
        lastCheckedAt = now;
    }

    void restart(VerificationMethod newMethod, String newChallengeHash) {
        method = newMethod;
        challengeHash = newChallengeHash;
        status = TargetStatus.PENDING;
        verifiedAt = null;
        expiresAt = null;
    }

    /**
     * Whether this host may receive load right now.
     *
     * @param now current time
     * @return true when verified and not expired
     */
    public boolean isVerifiedAt(Instant now) {
        return status == TargetStatus.VERIFIED && expiresAt != null && now.isBefore(expiresAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getHost() {
        return host;
    }

    public VerificationMethod getMethod() {
        return method;
    }

    String getChallengeHash() {
        return challengeHash;
    }

    public TargetStatus getStatus() {
        return status;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getLastCheckedAt() {
        return lastCheckedAt;
    }
}
