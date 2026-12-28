package io.github.kenkanike.meteor.api.metric;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.util.List;
import java.util.UUID;

/**
 * Published after a batch of per-second rows is stored, so live views can update.
 *
 * @param runId the run
 * @param userId the run's owner
 * @param rows the stored rows
 */
public record MetricsReceived(UUID runId, UUID userId, List<SecondMetrics> rows) {
}
