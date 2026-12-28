package io.github.kenkanike.meteor.api.cleanup;

import io.github.kenkanike.meteor.api.metric.RunMetricStore;
import io.github.kenkanike.meteor.api.run.RunService;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Keeps the free database small and ends runs whose runner went away.
 *
 * <ul>
 *   <li>Every 5 minutes: cancel runs nobody picked up and fail runs whose runner stopped reporting.</li>
 *   <li>Every night: delete per-request rows older than the retention period. Each run keeps its {@code ALL}
 *       rows, so old runs still have a chart.</li>
 * </ul>
 */
@Component
public class CleanupJob {

    private static final Logger LOG = LoggerFactory.getLogger(CleanupJob.class);

    private final RunService runs;
    private final RunMetricStore metrics;
    private final Duration retention;
    private final Clock clock;

    public CleanupJob(RunService runs, RunMetricStore metrics,
                      @Value("${meteor.retention.request-rows:30d}") Duration retention, Clock clock) {
        this.runs = runs;
        this.metrics = metrics;
        this.retention = retention;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${meteor.cleanup.stale-runs-every:5m}", initialDelayString = "1m")
    public int endStaleRuns() {
        int ended = runs.expireStale();
        if (ended > 0) {
            LOG.info("Ended {} stale runs", ended);
        }
        return ended;
    }

    @Scheduled(cron = "${meteor.cleanup.metrics-cron:0 15 3 * * *}", zone = "UTC")
    public int pruneRequestRows() {
        int deleted = metrics.deleteLabelRowsBefore(clock.instant().minus(retention));
        LOG.info("Removed {} per-request metric rows older than {}", deleted, retention);
        return deleted;
    }
}
