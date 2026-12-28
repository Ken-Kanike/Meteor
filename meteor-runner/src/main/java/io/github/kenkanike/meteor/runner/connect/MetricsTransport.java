package io.github.kenkanike.meteor.runner.connect;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Carries a run's per-second rows from the runner to the api.
 *
 * <p>The hosted service uses {@link HttpMetricsTransport}. The local and Kubernetes stacks can use Kafka instead.
 * Either way the answer says whether the run should stop.
 */
public interface MetricsTransport extends AutoCloseable {

    /**
     * Sends rows for one or more seconds.
     *
     * @param runId the run
     * @param rows the rows
     * @return true when the api wants the run stopped
     * @throws IOException when the rows could not be sent; the caller keeps them and tries again
     */
    boolean send(UUID runId, List<SecondMetrics> rows) throws IOException, InterruptedException;

    @Override
    default void close() {
    }
}
