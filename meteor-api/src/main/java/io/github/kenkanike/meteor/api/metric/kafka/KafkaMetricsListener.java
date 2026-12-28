package io.github.kenkanike.meteor.api.metric.kafka;

import io.github.kenkanike.meteor.api.metric.MetricService;
import io.github.kenkanike.meteor.core.metrics.RunMetricsBatch;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads runner batches from Kafka and stores them the same way as batches sent over HTTPS.
 *
 * <p>A batch that can't be read, or that names a run its runner doesn't own, is logged and skipped so it can't
 * block the partition.
 */
public class KafkaMetricsListener {

    private static final Logger LOG = LoggerFactory.getLogger(KafkaMetricsListener.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final MetricService metrics;
    private final AtomicLong stored = new AtomicLong();
    private final AtomicLong skipped = new AtomicLong();

    public KafkaMetricsListener(MetricService metrics) {
        this.metrics = metrics;
    }

    @KafkaListener(id = "meteor-run-metrics", topics = RunMetricsBatch.TOPIC)
    public void on(String message) {
        try {
            RunMetricsBatch batch = JSON.readValue(message, RunMetricsBatch.class);
            metrics.ingest(UUID.fromString(batch.runnerId()), UUID.fromString(batch.runId()), batch.rows());
            stored.incrementAndGet();
        } catch (RuntimeException e) {
            skipped.incrementAndGet();
            LOG.warn("Skipped a metrics batch from Kafka: {}", e.getMessage());
        }
    }

    public long stored() {
        return stored.get();
    }

    public long skipped() {
        return skipped.get();
    }
}
