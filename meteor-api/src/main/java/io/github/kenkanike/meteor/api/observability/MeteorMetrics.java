package io.github.kenkanike.meteor.api.observability;

import io.github.kenkanike.meteor.api.metric.MetricsReceived;
import io.github.kenkanike.meteor.api.run.RunStatusChanged;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Business metrics, next to the HTTP, JVM and database ones Spring Boot already records.
 *
 * <ul>
 *   <li>{@code meteor.runs.status}: run status changes, tagged by the new status</li>
 *   <li>{@code meteor.metric.rows}: per-second rows received from runners</li>
 * </ul>
 * AI calls are counted by {@code AiGateway} as {@code meteor.ai.calls}, tagged by provider and outcome.
 */
@Component
public class MeteorMetrics {

    private final MeterRegistry registry;
    private final Counter rows;

    public MeteorMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.rows = Counter.builder("meteor.metric.rows")
                .description("Per-second rows received from runners")
                .register(registry);
    }

    @EventListener
    public void on(RunStatusChanged event) {
        registry.counter("meteor.runs.status", "status", event.status().name()).increment();
    }

    @EventListener
    public void on(MetricsReceived event) {
        rows.increment(event.rows().size());
    }
}
