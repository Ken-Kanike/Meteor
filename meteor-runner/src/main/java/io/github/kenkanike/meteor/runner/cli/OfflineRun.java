package io.github.kenkanike.meteor.runner.cli;

import io.github.kenkanike.meteor.core.MeteorInfo;
import io.github.kenkanike.meteor.core.jmeter.JmeterPlanConverter;
import io.github.kenkanike.meteor.core.jmeter.JmxFiles;
import io.github.kenkanike.meteor.core.jmeter.JmxReport;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import io.github.kenkanike.meteor.core.safety.SafetyCheck;
import io.github.kenkanike.meteor.core.safety.Violation;
import io.github.kenkanike.meteor.runner.engine.AutoStop;
import io.github.kenkanike.meteor.runner.engine.HeadlessRun;
import io.github.kenkanike.meteor.runner.metrics.MetricsCollector;
import io.github.kenkanike.meteor.runner.metrics.RunSummary;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Runs a plan or {@code .jmx} file from disk without the hosted service, and prints a summary table.
 */
public final class OfflineRun {

    /** Exit code when the run finished and met its pass rules. */
    public static final int PASSED = 0;
    /** Exit code when the run finished but broke a pass rule. */
    public static final int FAILED_CRITERIA = 1;
    /** Exit code when the run could not start. */
    public static final int NOT_STARTED = 2;

    private final PrintStream out;
    private final String version;
    private final RunCaps caps;

    public OfflineRun(PrintStream out, String version) {
        this(out, version, RunCaps.HOSTED);
    }

    OfflineRun(PrintStream out, String version, RunCaps caps) {
        this.out = out;
        this.version = version;
        this.caps = caps;
    }

    /**
     * Loads, checks and runs a test.
     *
     * @param options command options
     * @return an exit code
     */
    public int execute(RunOptions options) {
        LoadedTest test;
        try {
            test = load(options);
        } catch (IOException | RuntimeException e) {
            out.println("Could not load " + options.planFile() + ": " + e.getMessage());
            return NOT_STARTED;
        }

        out.println("This test sends load to: " + String.join(", ", test.hosts()));
        if (!options.confirmOwnership()) {
            out.println("Only test systems you own or may test. Add --confirm-ownership to go ahead.");
            return NOT_STARTED;
        }

        RunSummary summary = new RunSummary();
        AutoStop autoStop = new AutoStop(caps, summary::add);
        test.tree().add(test.tree().getArray()[0], new MetricsCollector(autoStop));
        HeadlessRun run = new HeadlessRun(test.tree());
        autoStop.attach(run);
        HeadlessRun.RunOutcome outcome = run.run();

        out.println();
        out.print(summary.table());
        out.printf(Locale.ROOT, "%nRan for %d s.%n", outcome.duration().toSeconds());
        if (outcome.stoppedEarly()) {
            out.println("The run " + outcome.stopReason() + ".");
            return FAILED_CRITERIA;
        }

        List<String> failures = summary.failedCriteria(test.criteria());
        if (failures.isEmpty()) {
            out.println(test.criteria().isEmpty() ? "No pass rules were set." : "All pass rules met.");
            return PASSED;
        }
        failures.forEach(f -> out.println("Failed: " + f));
        return FAILED_CRITERIA;
    }

    private LoadedTest load(RunOptions options) throws IOException {
        Path file = options.planFile();
        String content = Files.readString(file, StandardCharsets.UTF_8);
        String userAgent = MeteorInfo.userAgent(version, "offline");
        if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jmx")) {
            JmxReport report = JmxFiles.inspect(content);
            report.findings().forEach(f -> out.println("Note: " + f.element() + ": " + f.detail()));
            return new LoadedTest(JmxFiles.load(content, options.allowScripts()), report.hosts(), List.of());
        }
        MeteorPlan plan = PlanJson.read(content);
        List<Violation> violations = SafetyCheck.check(plan, plan.hosts(), caps);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(violations.get(0).detail());
        }
        return new LoadedTest(JmeterPlanConverter.toTestTree(plan, userAgent), plan.hosts(), plan.criteria());
    }
}
