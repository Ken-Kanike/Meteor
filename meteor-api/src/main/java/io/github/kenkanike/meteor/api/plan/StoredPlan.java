package io.github.kenkanike.meteor.api.plan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/**
 * A saved load test: either a Meteor plan (JSON) or an uploaded JMeter file.
 */
@Entity
@Table(name = "test_plan")
public class StoredPlan {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PlanSource source;

    @Column(name = "plan_json")
    private String planJson;

    @Column(name = "jmx_xml")
    private String jmxXml;

    @Version
    @Column(nullable = false)
    private int version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StoredPlan() {
    }

    private StoredPlan(UUID userId, String name, PlanSource source, String planJson, String jmxXml, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.name = name;
        this.source = source;
        this.planJson = planJson;
        this.jmxXml = jmxXml;
        this.createdAt = now;
        this.updatedAt = now;
    }

    static StoredPlan ofPlan(UUID userId, String name, PlanSource source, String planJson, Instant now) {
        return new StoredPlan(userId, name, source, planJson, null, now);
    }

    static StoredPlan ofJmx(UUID userId, String name, String jmxXml, Instant now) {
        return new StoredPlan(userId, name, PlanSource.JMX, null, jmxXml, now);
    }

    void replacePlan(String newName, String newPlanJson, Instant now) {
        if (source == PlanSource.JMX) {
            throw new IllegalArgumentException("uploaded .jmx files can't be edited here; upload a new version");
        }
        this.name = newName;
        this.planJson = newPlanJson;
        this.source = PlanSource.MANUAL;
        this.updatedAt = now;
    }

    public boolean isJmx() {
        return source == PlanSource.JMX;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public PlanSource getSource() {
        return source;
    }

    public String getPlanJson() {
        return planJson;
    }

    public String getJmxXml() {
        return jmxXml;
    }

    public int getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
