package io.github.kenkanike.meteor.runner.connect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.metrics.RunMetricsBatch;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

@Testcontainers
class KafkaBrokerTest {

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.1");

    @Test
    void batchesReachARealBrokerInOrderForOneRun() throws Exception {
        UUID run = UUID.randomUUID();
        try (StubApi api = new StubApi();
             KafkaMetricsTransport transport = new KafkaMetricsTransport(KAFKA.getBootstrapServers(), UUID.randomUUID(),
                     new ApiClient(api.base(), StubApi.TOKEN, "test"));
             KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                     ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                     ConsumerConfig.GROUP_ID_CONFIG, "test",
                     ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                     ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                     ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class))) {
            for (long second = 1; second <= 3; second++) {
                transport.send(run, List.of(new SecondMetrics(second, SecondMetrics.ALL, second, 0, 1, 1, 1, 1, 1, 1)));
            }

            consumer.subscribe(List.of(RunMetricsBatch.TOPIC));
            List<ConsumerRecord<String, String>> received = new ArrayList<>();
            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (received.size() < 3 && System.nanoTime() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(received::add);
            }

            assertThat(received).extracting(ConsumerRecord::key).containsOnly(run.toString());
            assertThat(received).extracting(r -> ApiClient.JSON.readTree(r.value()).get("rows").get(0).get("epochSecond").asLong())
                    .containsExactly(1L, 2L, 3L);
        }
    }
}
