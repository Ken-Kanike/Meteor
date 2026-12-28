package io.github.kenkanike.meteor.core.metrics;

import java.util.List;
import java.util.Objects;

/**
 * One message on the Kafka metrics topic: a runner's rows for one or more seconds of a run.
 *
 * <p>The message is keyed by run id, so a run's batches stay in order on one partition.
 *
 * @param runId the run
 * @param runnerId the sending runner; the api checks it owns the run
 * @param rows per-second rows
 */
public record RunMetricsBatch(String runId, String runnerId, List<SecondMetrics> rows) {

    /** Topic that carries run metrics. */
    public static final String TOPIC = "meteor.run-metrics";

    public RunMetricsBatch {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(runnerId, "runnerId");
        rows = List.copyOf(rows);
    }
}
