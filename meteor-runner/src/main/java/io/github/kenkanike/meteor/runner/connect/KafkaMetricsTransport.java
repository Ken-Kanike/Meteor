package io.github.kenkanike.meteor.runner.connect;

import io.github.kenkanike.meteor.core.metrics.RunMetricsBatch;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;

/**
 * Publishes rows to Kafka for the local and Kubernetes stacks.
 *
 * <p>Kafka gives no reply, so the transport asks the api whether to stop at most every five seconds. Use it only
 * where Kafka sits on a private network: the api trusts the runner id in each message after checking it owns the run.
 */
public class KafkaMetricsTransport implements MetricsTransport {

    static final Duration STOP_CHECK_EVERY = Duration.ofSeconds(5);
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final Producer<String, String> producer;
    private final String runnerId;
    private final ApiClient api;
    private final Clock clock;
    private Instant nextStopCheck = Instant.MIN;

    public KafkaMetricsTransport(String bootstrapServers, UUID runnerId, ApiClient api) {
        this(new KafkaProducer<>(config(bootstrapServers)), runnerId, api, Clock.systemUTC());
    }

    KafkaMetricsTransport(Producer<String, String> producer, UUID runnerId, ApiClient api, Clock clock) {
        this.producer = producer;
        this.runnerId = runnerId.toString();
        this.api = api;
        this.clock = clock;
    }

    static Properties config(String bootstrapServers) {
        Properties props = new Properties();
        props.putAll(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName(),
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName(),
                ProducerConfig.ACKS_CONFIG, "all",
                ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, "true",
                ProducerConfig.LINGER_MS_CONFIG, "20",
                ProducerConfig.COMPRESSION_TYPE_CONFIG, "lz4",
                ProducerConfig.CLIENT_ID_CONFIG, "meteor-runner"));
        return props;
    }

    @Override
    public synchronized boolean send(UUID runId, List<SecondMetrics> rows) throws IOException, InterruptedException {
        String value = ApiClient.JSON.writeValueAsString(new RunMetricsBatch(runId.toString(), runnerId, rows));
        try {
            producer.send(new ProducerRecord<>(RunMetricsBatch.TOPIC, runId.toString(), value))
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("could not publish metrics to Kafka", e);
        }
        Instant now = clock.instant();
        if (now.isBefore(nextStopCheck)) {
            return false;
        }
        nextStopCheck = now.plus(STOP_CHECK_EVERY);
        return api.shouldStop(runId);
    }

    @Override
    public void close() {
        producer.close(Duration.ofSeconds(5));
    }
}
