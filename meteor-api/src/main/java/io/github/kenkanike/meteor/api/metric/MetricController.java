package io.github.kenkanike.meteor.api.metric;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stored per-second results for a run, for charts and reports.
 */
@RestController
public class MetricController {

    private final MetricService metrics;

    public MetricController(MetricService metrics) {
        this.metrics = metrics;
    }

    /**
     * A run's rows, oldest first.
     *
     * @param me the signed-in user
     * @param id the run
     * @param label one request label; {@code ALL} (the default) for totals; {@code *} for every label
     * @return rows
     */
    @GetMapping("/api/v1/runs/{id}/metrics")
    public List<SecondMetrics> history(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id,
                                       @RequestParam(defaultValue = SecondMetrics.ALL) String label) {
        return metrics.history(me.userId(), id, "*".equals(label) ? null : label);
    }
}
