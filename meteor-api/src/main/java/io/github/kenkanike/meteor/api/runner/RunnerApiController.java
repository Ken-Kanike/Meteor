package io.github.kenkanike.meteor.api.runner;

import io.github.kenkanike.meteor.api.metric.MetricService;
import io.github.kenkanike.meteor.api.run.RunJob;
import io.github.kenkanike.meteor.api.run.RunService;
import io.github.kenkanike.meteor.api.security.RunnerAuthentication;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints the runner calls with its pairing token.
 */
@RestController
@RequestMapping("/api/v1/runner")
public class RunnerApiController {

    private final RunService runs;
    private final MetricService metrics;
    private final Duration longPoll;

    public RunnerApiController(RunService runs, MetricService metrics,
                               @Value("${meteor.runner.long-poll:25s}") Duration longPoll) {
        this.runs = runs;
        this.metrics = metrics;
        this.longPoll = longPoll;
    }

    @GetMapping("/whoami")
    public WhoAmI whoami(RunnerAuthentication runner) {
        return new WhoAmI(runner.runnerId());
    }

    /**
     * Waits up to the long-poll time for a run. Answers 204 when nothing is queued.
     *
     * @param runner the calling runner
     * @return the job, or 204
     * @throws InterruptedException if the wait is interrupted
     */
    @GetMapping("/jobs/next")
    public ResponseEntity<RunJob> next(RunnerAuthentication runner) throws InterruptedException {
        long deadline = System.nanoTime() + longPoll.toNanos();
        do {
            Optional<RunJob> job = runs.claimNext(runner.runnerId(), runner.userId());
            if (job.isPresent()) {
                return ResponseEntity.ok(job.get());
            }
            Thread.sleep(1000);
        } while (System.nanoTime() < deadline);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/runs/{id}/status")
    public StatusAnswer status(RunnerAuthentication runner, @PathVariable UUID id,
                               @RequestBody RunService.StatusReport report) {
        runs.report(runner.runnerId(), id, report);
        return new StatusAnswer(runs.shouldStop(runner.runnerId(), id));
    }

    /**
     * Whether the run should stop, for runners that send results over Kafka and get no reply.
     *
     * @param runner the calling runner
     * @param id the run
     * @return whether to stop
     */
    @GetMapping("/runs/{id}/stop")
    public StatusAnswer stopCheck(RunnerAuthentication runner, @PathVariable UUID id) {
        return new StatusAnswer(runs.shouldStop(runner.runnerId(), id));
    }

    /**
     * Takes a batch of per-second rows. The answer says whether the run should stop.
     *
     * @param runner the calling runner
     * @param id the run
     * @param rows rows for one or more seconds
     * @return whether to stop
     */
    @PostMapping("/runs/{id}/metrics")
    public StatusAnswer metrics(RunnerAuthentication runner, @PathVariable UUID id,
                                @RequestBody List<SecondMetrics> rows) {
        metrics.ingest(runner.runnerId(), id, rows);
        return new StatusAnswer(runs.shouldStop(runner.runnerId(), id));
    }

    public record WhoAmI(UUID runnerId) {
    }

    /**
     * Reply to a status report.
     *
     * @param stop whether the runner should stop the run now
     */
    public record StatusAnswer(boolean stop) {
    }
}
