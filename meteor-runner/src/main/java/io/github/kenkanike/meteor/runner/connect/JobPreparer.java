package io.github.kenkanike.meteor.runner.connect;

import io.github.kenkanike.meteor.core.MeteorInfo;
import io.github.kenkanike.meteor.core.jmeter.JmeterPlanConverter;
import io.github.kenkanike.meteor.core.jmeter.JmxFiles;
import io.github.kenkanike.meteor.core.jmeter.JmxFinding;
import io.github.kenkanike.meteor.core.jmeter.JmxReport;
import io.github.kenkanike.meteor.core.manifest.ContentHash;
import io.github.kenkanike.meteor.core.manifest.ManifestException;
import io.github.kenkanike.meteor.core.manifest.ManifestVerifier;
import io.github.kenkanike.meteor.core.manifest.RunManifest;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import io.github.kenkanike.meteor.core.safety.SafetyCheck;
import io.github.kenkanike.meteor.core.safety.Violation;
import io.github.kenkanike.meteor.runner.engine.JmxHardening;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.jorphan.collections.HashTree;

/**
 * Checks a job against its signed manifest and turns it into a runnable JMeter tree.
 *
 * <p>The runner trusts only the manifest. A job whose manifest doesn't verify, has expired, names another run or
 * covers different content is refused, as is any test that would call a host the manifest doesn't list.
 */
public class JobPreparer {

    private final ManifestVerifier verifier;
    private final boolean allowScripts;
    private final String version;
    private final Clock clock;

    public JobPreparer(ManifestVerifier verifier, boolean allowScripts, String version, Clock clock) {
        this.verifier = verifier;
        this.allowScripts = allowScripts;
        this.version = version;
        this.clock = clock;
    }

    /**
     * Verifies and prepares a job.
     *
     * @param job the job
     * @return the tree and its manifest
     * @throws JobRejectedException when the job must not run
     */
    public Prepared prepare(ApiClient.Job job) {
        RunManifest manifest;
        try {
            manifest = verifier.verify(job.manifest(), clock.instant());
        } catch (ManifestException e) {
            throw new JobRejectedException("the run's manifest is not valid: " + e.getMessage());
        }
        if (!manifest.runId().equals(job.runId().toString())) {
            throw new JobRejectedException("the manifest belongs to another run");
        }
        if (!manifest.contentSha256().equals(ContentHash.of(job.content()))) {
            throw new JobRejectedException("the test does not match its manifest");
        }
        String userAgent = MeteorInfo.userAgent(version, job.runId().toString());
        HashTree tree = switch (job.kind()) {
            case "PLAN" -> preparePlan(job.content(), manifest, userAgent);
            case "JMX" -> prepareJmx(job.content(), manifest);
            default -> throw new JobRejectedException("unknown job kind " + job.kind());
        };
        return new Prepared(tree, manifest);
    }

    private HashTree preparePlan(String content, RunManifest manifest, String userAgent) {
        MeteorPlan plan = PlanJson.read(content);
        List<Violation> violations = SafetyCheck.check(plan, manifest.hosts(), manifest.caps());
        if (!violations.isEmpty()) {
            throw new JobRejectedException(violations.get(0).detail());
        }
        return JmeterPlanConverter.toTestTree(plan, userAgent);
    }

    private HashTree prepareJmx(String content, RunManifest manifest) {
        JmxReport report = JmxFiles.inspect(content);
        if (report.findings().stream().anyMatch(f -> f.kind() == JmxFinding.Kind.DYNAMIC_HOST)) {
            throw new JobRejectedException("the test builds hosts from variables, which can't be checked");
        }
        Set<String> extra = new HashSet<>(report.hosts());
        extra.removeAll(manifest.hosts());
        if (!extra.isEmpty()) {
            throw new JobRejectedException("the test calls hosts its manifest doesn't allow: " + extra);
        }
        if (report.runsScripts() && !allowScripts) {
            throw new JobRejectedException("the test runs scripts; start the runner with --allow-scripts to allow them");
        }
        HashTree tree = JmxFiles.load(content, allowScripts);
        JmxHardening.apply(tree, manifest.caps());
        return tree;
    }

    /**
     * A runnable job.
     *
     * @param tree JMeter test tree
     * @param manifest the verified manifest
     */
    public record Prepared(HashTree tree, RunManifest manifest) {
    }

    /** Thrown when a job must not run. */
    public static class JobRejectedException extends RuntimeException {
        public JobRejectedException(String message) {
            super(message);
        }
    }
}
