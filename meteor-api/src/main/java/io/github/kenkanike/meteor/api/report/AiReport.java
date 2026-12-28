package io.github.kenkanike.meteor.api.report;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A stored AI write-up: a run report or a {@code .jmx} explanation. Stored by the hash of its input, so the same
 * question is never paid for twice.
 */
@Entity
@Table(name = "ai_report")
public class AiReport {

    /** What a report is about. */
    public enum Kind {
        RUN_REPORT,
        JMX_EXPLANATION
    }

    @Id
    private UUID id;

    @Column(name = "run_id")
    private UUID runId;

    @Column(name = "plan_id")
    private UUID planId;

    @Column(nullable = false)
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private Kind kind;

    @Column(nullable = false)
    private String model;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "input_hash", nullable = false)
    private String inputHash;

    @Column(name = "facts_json")
    private String factsJson;

    @Column(name = "body_md", nullable = false)
    private String bodyMd;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AiReport() {
    }

    public AiReport(UUID runId, UUID planId, Kind kind, String model, String inputHash, String factsJson,
                    String bodyMd, Instant now) {
        this.id = UUID.randomUUID();
        this.runId = runId;
        this.planId = planId;
        this.kind = kind;
        this.model = model;
        this.inputHash = inputHash;
        this.factsJson = factsJson;
        this.bodyMd = bodyMd;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRunId() {
        return runId;
    }

    public UUID getPlanId() {
        return planId;
    }

    public Kind getKind() {
        return kind;
    }

    public String getModel() {
        return model;
    }

    public String getInputHash() {
        return inputHash;
    }

    public String getFactsJson() {
        return factsJson;
    }

    public String getBodyMd() {
        return bodyMd;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
