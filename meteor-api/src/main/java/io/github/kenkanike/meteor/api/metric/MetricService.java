package io.github.kenkanike.meteor.api.metric;

import io.github.kenkanike.meteor.api.run.Run;
import io.github.kenkanike.meteor.api.run.RunRepository;
import io.github.kenkanike.meteor.api.run.RunStatus;
import io.github.kenkanike.meteor.api.web.NotFoundException;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Takes per-second rows from runners and serves them back for charts.
 *
 * <p>Only rollups arrive here: one row per request label per second. Raw samples never leave the user's machine.
 */
@Service
public class MetricService {

    /** Most rows one batch may hold. */
    public static final int MAX_ROWS_PER_BATCH = 2_000;
    static final int MAX_LABEL = 120;
    private static final long FUTURE_SLACK_SECONDS = 300;

    private final RunRepository runs;
    private final RunMetricStore store;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public MetricService(RunRepository runs, RunMetricStore store, ApplicationEventPublisher events, Clock clock) {
        this.runs = runs;
        this.store = store;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Stores a batch from the runner that owns the run.
     *
     * @param runnerId sending runner
     * @param runId the run
     * @param rows per-second rows
     */
    @Transactional
    public void ingest(UUID runnerId, UUID runId, List<SecondMetrics> rows) {
        Run run = runs.findByIdAndRunnerId(runId, runnerId).orElseThrow(() -> new NotFoundException("run"));
        if (run.getStatus() != RunStatus.RUNNING && run.getStatus() != RunStatus.STOPPING) {
            throw new IllegalStateException("this run is not accepting results");
        }
        if (rows.size() > MAX_ROWS_PER_BATCH) {
            throw new IllegalArgumentException("send at most " + MAX_ROWS_PER_BATCH + " rows at a time");
        }
        long latest = clock.instant().getEpochSecond() + FUTURE_SLACK_SECONDS;
        List<SecondMetrics> clean = rows.stream()
                .peek(row -> {
                    if (row.epochSecond() > latest) {
                        throw new IllegalArgumentException("a row is dated in the future");
                    }
                })
                .map(MetricService::trimLabel)
                .toList();
        store.save(runId, clean);
        events.publishEvent(new MetricsReceived(runId, run.getUserId(), clean));
    }

    /**
     * Reads a run's rows for its owner.
     *
     * @param userId owner
     * @param runId the run
     * @param label one label, {@code ALL} for totals, or null for everything
     * @return rows, oldest first
     */
    @Transactional(readOnly = true)
    public List<SecondMetrics> history(UUID userId, UUID runId, String label) {
        runs.findByIdAndUserId(runId, userId).orElseThrow(() -> new NotFoundException("run"));
        return store.find(runId, label);
    }

    private static SecondMetrics trimLabel(SecondMetrics row) {
        if (row.label().length() <= MAX_LABEL) {
            return row;
        }
        return new SecondMetrics(row.epochSecond(), row.label().substring(0, MAX_LABEL), row.samples(), row.errors(),
                row.p50Ms(), row.p90Ms(), row.p95Ms(), row.p99Ms(), row.maxMs(), row.bytes());
    }
}
