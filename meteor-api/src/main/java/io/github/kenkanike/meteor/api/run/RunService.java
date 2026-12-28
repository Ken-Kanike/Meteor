package io.github.kenkanike.meteor.api.run;

import io.github.kenkanike.meteor.api.audit.AuditLog;
import io.github.kenkanike.meteor.api.manifest.ManifestService;
import io.github.kenkanike.meteor.api.plan.PlanService;
import io.github.kenkanike.meteor.api.plan.StoredPlan;
import io.github.kenkanike.meteor.api.runner.RunnerRepository;
import io.github.kenkanike.meteor.api.target.TargetService;
import io.github.kenkanike.meteor.api.web.NotFoundException;
import io.github.kenkanike.meteor.core.jmeter.JmxFinding;
import io.github.kenkanike.meteor.core.jmeter.JmxReport;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import io.github.kenkanike.meteor.core.safety.SafetyCheck;
import io.github.kenkanike.meteor.core.safety.Violation;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Starts, hands out, tracks and stops runs.
 *
 * <p>A run starts only when every host it calls is verified for the user and its load fits the caps. Each user has
 * one active run at a time.
 */
@Service
public class RunService {

    private static final EnumSet<RunStatus> ACTIVE =
            EnumSet.of(RunStatus.QUEUED, RunStatus.CLAIMED, RunStatus.RUNNING, RunStatus.STOPPING);

    static final Duration QUEUE_WAIT = Duration.ofHours(1);
    static final Duration GRACE = Duration.ofMinutes(15);

    private final RunRepository runs;
    private final RunQueue queue;
    private final PlanService plans;
    private final TargetService targets;
    private final RunnerRepository runners;
    private final ManifestService manifests;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public RunService(RunRepository runs, RunQueue queue, PlanService plans, TargetService targets,
                      RunnerRepository runners, ManifestService manifests, AuditLog audit,
                      ApplicationEventPublisher events, Clock clock) {
        this.events = events;
        this.manifests = manifests;
        this.runs = runs;
        this.queue = queue;
        this.plans = plans;
        this.targets = targets;
        this.runners = runners;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Queues a run of a saved plan.
     *
     * @param userId owner
     * @param planId plan to run
     * @param runnerId runner to use, or null for any of the user's runners
     * @return the queued run
     */
    @Transactional
    public Run start(UUID userId, UUID planId, UUID runnerId) {
        StoredPlan plan = plans.get(userId, planId);
        if (runnerId != null) {
            runners.findByIdAndUserId(runnerId, userId)
                    .filter(r -> r.isActive())
                    .orElseThrow(() -> new NotFoundException("runner"));
        }
        if (runs.existsByUserIdAndStatusIn(userId, ACTIVE)) {
            throw new IllegalStateException("you already have a run in progress; stop it or wait for it to finish");
        }
        Set<String> verified = targets.verifiedHosts(userId);
        LoadProfile load = checkPlan(plan, verified);
        Run run = runs.save(new Run(planId, userId, runnerId, load.users(), load.rampUpSeconds(), load.holdSeconds(),
                Instant.now(clock)));
        audit.record(userId, "run.started", run.getId() + " " + plan.getName());
        return run;
    }

    private LoadProfile checkPlan(StoredPlan plan, Set<String> verified) {
        if (plan.isJmx()) {
            JmxReport report = plans.inspect(plan.getUserId(), plan.getId());
            report.findings().stream()
                    .filter(f -> f.kind() == JmxFinding.Kind.DYNAMIC_HOST)
                    .findFirst()
                    .ifPresent(f -> {
                        throw new IllegalArgumentException(f.element() + ": " + f.detail());
                    });
            Set<String> unverified = new TreeSet<>(report.hosts());
            unverified.removeAll(verified);
            if (!unverified.isEmpty()) {
                throw new IllegalArgumentException("verify these hosts first: " + String.join(", ", unverified));
            }
            if (report.hosts().isEmpty()) {
                throw new IllegalArgumentException("this .jmx file names no HTTP hosts Meteor can check");
            }
            RunCaps caps = RunCaps.HOSTED;
            return new LoadProfile(caps.maxUsers(), 0, caps.maxDurationSeconds());
        }
        MeteorPlan meteorPlan = PlanJson.read(plan.getPlanJson());
        List<Violation> violations = SafetyCheck.check(meteorPlan, verified, RunCaps.HOSTED);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(violations.get(0).detail());
        }
        return meteorPlan.load();
    }

    /**
     * Gives a runner its next run, if one is waiting.
     *
     * @param runnerId the runner
     * @param userId the runner's owner
     * @return the job, if one was claimed
     */
    @Transactional
    public Optional<RunJob> claimNext(UUID runnerId, UUID userId) {
        return queue.claim(runnerId, userId).map(runId -> {
            Run run = runs.findById(runId).orElseThrow();
            StoredPlan plan = plans.get(userId, run.getPlanId());
            RunJob.Kind kind = plan.isJmx() ? RunJob.Kind.JMX : RunJob.Kind.PLAN;
            String content = plan.isJmx() ? plan.getJmxXml() : plan.getPlanJson();
            Set<String> needed = plan.isJmx() ? plans.inspect(userId, plan.getId()).hosts()
                    : PlanJson.read(content).hosts();
            Set<String> allowed = new TreeSet<>(needed);
            allowed.retainAll(targets.verifiedHosts(userId));
            String manifest = manifests.issue(runId, userId, allowed, RunCaps.HOSTED, content);
            return new RunJob(runId, kind, content, allowed, RunCaps.HOSTED, manifest);
        });
    }

    /**
     * Records a status report from the runner that owns the run.
     *
     * @param runnerId reporting runner
     * @param runId the run
     * @param report what happened
     * @return the run after the update
     */
    @Transactional
    public Run report(UUID runnerId, UUID runId, StatusReport report) {
        Run run = runs.findByIdAndRunnerId(runId, runnerId).orElseThrow(() -> new NotFoundException("run"));
        Instant now = Instant.now(clock);
        switch (report.state()) {
            case RUNNING -> run.started(now);
            case FINISHED -> run.finished(report.detail(), now);
            case FAILED -> run.failed(report.detail() == null ? "the runner could not run this test" : report.detail(), now);
        }
        events.publishEvent(RunStatusChanged.of(run));
        return run;
    }

    /**
     * Asks a run to stop. A queued run is cancelled at once; a running one stops when its runner next reports.
     *
     * @param userId owner
     * @param runId the run
     * @return the run after the request
     */
    @Transactional
    public Run stop(UUID userId, UUID runId) {
        Run run = get(userId, runId);
        run.askToStop("stopped by the user", Instant.now(clock));
        audit.record(userId, "run.stop", runId.toString());
        events.publishEvent(RunStatusChanged.of(run));
        return run;
    }

    /**
     * Whether the runner should stop this run now.
     *
     * @param runnerId reporting runner
     * @param runId the run
     * @return true when the run is no longer meant to be running
     */
    @Transactional(readOnly = true)
    public boolean shouldStop(UUID runnerId, UUID runId) {
        return runs.findByIdAndRunnerId(runId, runnerId)
                .map(run -> run.getStatus() != RunStatus.RUNNING && run.getStatus() != RunStatus.CLAIMED)
                .orElse(true);
    }

    /**
     * Ends runs that can no longer finish on their own. A queued run nobody picked up within an hour is cancelled.
     * A started run is failed once it is 15 minutes past the longest it could have taken.
     *
     * @return how many runs were ended
     */
    @Transactional
    public int expireStale() {
        Instant now = Instant.now(clock);
        int ended = 0;
        for (Run run : runs.findTop200ByStatusInAndCreatedAtBefore(ACTIVE, now.minus(QUEUE_WAIT))) {
            if (run.getStatus() == RunStatus.QUEUED) {
                run.askToStop("no runner picked this run up within an hour", now);
            } else {
                Instant began = run.getStartedAt() != null ? run.getStartedAt() : run.getCreatedAt();
                Instant latest = began.plusSeconds(run.getRampUpSeconds() + run.getHoldSeconds()).plus(GRACE);
                if (now.isBefore(latest)) {
                    continue;
                }
                run.failed("the runner stopped reporting", now);
            }
            events.publishEvent(RunStatusChanged.of(run));
            ended++;
        }
        return ended;
    }

    @Transactional(readOnly = true)
    public Run get(UUID userId, UUID runId) {
        return runs.findByIdAndUserId(runId, userId).orElseThrow(() -> new NotFoundException("run"));
    }

    @Transactional(readOnly = true)
    public List<Run> recent(UUID userId) {
        return runs.findTop50ByUserIdOrderByCreatedAtDesc(userId);
    }

    /**
     * A runner's report about a run.
     *
     * @param state what happened
     * @param detail optional explanation, such as a stop reason or error
     */
    public record StatusReport(State state, String detail) {

        /** States a runner can report. */
        public enum State {
            RUNNING,
            FINISHED,
            FAILED
        }

        public StatusReport {
            if (detail != null && detail.length() > 300) {
                detail = detail.substring(0, 300);
            }
        }
    }
}
