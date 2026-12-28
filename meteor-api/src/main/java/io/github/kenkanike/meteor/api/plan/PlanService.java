package io.github.kenkanike.meteor.api.plan;

import io.github.kenkanike.meteor.api.web.NotFoundException;
import io.github.kenkanike.meteor.core.MeteorInfo;
import io.github.kenkanike.meteor.core.jmeter.JmeterPlanConverter;
import io.github.kenkanike.meteor.core.jmeter.JmxFiles;
import io.github.kenkanike.meteor.core.jmeter.JmxReport;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves, edits, imports and exports load tests.
 *
 * <p>The api only inspects uploaded {@code .jmx} files; it never loads or runs them.
 */
@Service
public class PlanService {

    /** Most saved plans per account. */
    public static final int MAX_PLANS = 50;

    /** Largest plan JSON accepted: 256 KB. */
    public static final int MAX_PLAN_BYTES = 256 * 1024;

    private final StoredPlanRepository plans;
    private final Clock clock;
    private final String version;

    public PlanService(StoredPlanRepository plans, Clock clock, @Value("${meteor.version:dev}") String version) {
        this.plans = plans;
        this.clock = clock;
        this.version = version;
    }

    /**
     * Saves a new Meteor plan after validating it.
     *
     * @param userId owner
     * @param planJson plan JSON
     * @param source where the plan came from
     * @return the stored plan
     */
    @Transactional
    public StoredPlan create(UUID userId, String planJson, PlanSource source) {
        MeteorPlan plan = parse(planJson);
        checkRoom(userId);
        return plans.save(StoredPlan.ofPlan(userId, plan.name(), source, PlanJson.write(plan), Instant.now(clock)));
    }

    /**
     * Replaces a plan, refusing the change if someone saved it since the caller loaded it.
     *
     * @param userId owner
     * @param planId plan to change
     * @param planJson new plan JSON
     * @param expectedVersion version the caller loaded
     * @return the updated plan
     */
    @Transactional
    public StoredPlan update(UUID userId, UUID planId, String planJson, int expectedVersion) {
        StoredPlan stored = get(userId, planId);
        if (stored.getVersion() != expectedVersion) {
            throw new IllegalStateException("this plan changed since you opened it; reload and try again");
        }
        MeteorPlan plan = parse(planJson);
        stored.replacePlan(plan.name(), PlanJson.write(plan), Instant.now(clock));
        return stored;
    }

    /**
     * Stores an uploaded {@code .jmx} file after a safety inspection.
     *
     * @param userId owner
     * @param name plan name
     * @param jmxXml file content
     * @return the stored plan and what the inspection found
     */
    @Transactional
    public Imported importJmx(UUID userId, String name, String jmxXml) {
        JmxReport report = JmxFiles.inspect(jmxXml);
        checkRoom(userId);
        String planName = name == null || name.isBlank() ? "Imported test" : name.strip();
        StoredPlan stored = plans.save(StoredPlan.ofJmx(userId, planName, jmxXml, Instant.now(clock)));
        return new Imported(stored, report);
    }

    /**
     * Returns a plan as {@code .jmx} for the JMeter desktop app.
     *
     * @param userId owner
     * @param planId plan to export
     * @return {@code .jmx} content
     */
    @Transactional(readOnly = true)
    public byte[] exportJmx(UUID userId, UUID planId) {
        StoredPlan stored = get(userId, planId);
        String xml = stored.isJmx() ? stored.getJmxXml()
                : JmxFiles.write(JmeterPlanConverter.toTestTree(
                        PlanJson.read(stored.getPlanJson()), MeteorInfo.userAgent(version, "exported")));
        return xml.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Inspection result for a stored {@code .jmx} plan.
     *
     * @param userId owner
     * @param planId plan
     * @return hosts and findings
     */
    @Transactional(readOnly = true)
    public JmxReport inspect(UUID userId, UUID planId) {
        StoredPlan stored = get(userId, planId);
        if (!stored.isJmx()) {
            return new JmxReport(PlanJson.read(stored.getPlanJson()).hosts(), List.of());
        }
        return JmxFiles.inspect(stored.getJmxXml());
    }

    @Transactional(readOnly = true)
    public StoredPlan get(UUID userId, UUID planId) {
        return plans.findByIdAndUserId(planId, userId).orElseThrow(() -> new NotFoundException("plan"));
    }

    @Transactional(readOnly = true)
    public List<StoredPlan> list(UUID userId) {
        return plans.findByUserIdOrderByUpdatedAtDesc(userId);
    }

    @Transactional
    public void remove(UUID userId, UUID planId) {
        plans.delete(get(userId, planId));
    }

    private static MeteorPlan parse(String planJson) {
        if (planJson != null && planJson.getBytes(StandardCharsets.UTF_8).length > MAX_PLAN_BYTES) {
            throw new IllegalArgumentException("plans are limited to 256 KB");
        }
        return PlanJson.read(planJson);
    }

    private void checkRoom(UUID userId) {
        if (plans.countByUserId(userId) >= MAX_PLANS) {
            throw new IllegalArgumentException("an account can save at most " + MAX_PLANS + " plans");
        }
    }

    /**
     * An imported {@code .jmx} file.
     *
     * @param plan the stored plan
     * @param report hosts and findings from the safety inspection
     */
    public record Imported(StoredPlan plan, JmxReport report) {
    }
}
