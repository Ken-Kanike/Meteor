package io.github.kenkanike.meteor.runner.connect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.core.metrics.RunMetricsBatch;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class KafkaMetricsTransportTest {

    private static final List<SecondMetrics> ROWS =
            List.of(new SecondMetrics(1, SecondMetrics.ALL, 4, 1, 1, 2, 3, 4, 5, 6));

    @Test
    void publishesABatchKeyedByRunAndChecksForStopsAtMostEveryFiveSeconds() throws Exception {
        try (StubApi api = new StubApi()) {
            MockProducer<String, String> producer = new MockProducer<>(true, null, new StringSerializer(), new StringSerializer());
            UUID runner = UUID.randomUUID();
            UUID run = UUID.randomUUID();
            KafkaMetricsTransport transport = new KafkaMetricsTransport(producer, runner,
                    new ApiClient(api.base(), StubApi.TOKEN, "test"), Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));

            api.askToStop = true;
            assertThat(transport.send(run, ROWS)).isTrue();
            assertThat(transport.send(run, ROWS)).isFalse();

            assertThat(producer.history()).hasSize(2);
            assertThat(producer.history().get(0).topic()).isEqualTo(RunMetricsBatch.TOPIC);
            assertThat(producer.history().get(0).key()).isEqualTo(run.toString());
            JsonNode body = ApiClient.JSON.readTree(producer.history().get(0).value());
            assertThat(body.get("runnerId").asString()).isEqualTo(runner.toString());
            assertThat(body.get("rows").get(0).get("samples").asLong()).isEqualTo(4);
        }
    }

    @Test
    void reportsAFailedPublishSoTheRowsAreKept() throws Exception {
        try (StubApi api = new StubApi()) {
            MockProducer<String, String> producer = new MockProducer<>(false, null, new StringSerializer(), new StringSerializer());
            KafkaMetricsTransport transport = new KafkaMetricsTransport(producer, UUID.randomUUID(),
                    new ApiClient(api.base(), StubApi.TOKEN, "test"), Clock.systemUTC());
            Thread failer = new Thread(() -> {
                while (!producer.errorNext(new RuntimeException("broker down"))) {
                    Thread.onSpinWait();
                }
            });
            failer.start();

            assertThatThrownBy(() -> transport.send(UUID.randomUUID(), ROWS)).isInstanceOf(IOException.class);
        }
    }
}
