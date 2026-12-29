package io.github.kenkanike.meteor.api.metric.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.metric.MetricService;
import io.github.kenkanike.meteor.api.plan.PlanService;
import io.github.kenkanike.meteor.api.plan.PlanSource;
import io.github.kenkanike.meteor.api.run.Run;
import io.github.kenkanike.meteor.api.run.RunService;
import io.github.kenkanike.meteor.api.runner.Runner;
import io.github.kenkanike.meteor.api.runner.RunnerService;
import io.github.kenkanike.meteor.api.target.DnsChallengeSource;
import io.github.kenkanike.meteor.api.target.TargetService;
import io.github.kenkanike.meteor.api.target.VerificationMethod;
import io.github.kenkanike.meteor.api.user.UserService;
import io.github.kenkanike.meteor.core.metrics.RunMetricsBatch;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {
        "meteor.metrics.kafka.enabled=true",
        "spring.kafka.listener.auto-startup=true",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "logging.level.org.apache.kafka=WARN"})
@Import({TestcontainersConfiguration.class, KafkaMetricsPathTest.Broker.class})
class KafkaMetricsPathTest {

    static final String PLAN = """
            {"name": "Kafka", "load": {"users": 5, "rampUpSeconds": 0, "holdSeconds": 30},
             "scenarios": [{"name": "s", "weight": 1, "steps": [
               {"name": "Home", "method": "GET", "url": "https://kafka.example.com/"}]}]}
            """;
    static final JsonMapper JSON = JsonMapper.builder().build();

    @MockitoBean
    DnsChallengeSource dns;

    @Autowired
    RunService runs;

    @Autowired
    PlanService plans;

    @Autowired
    TargetService targets;

    @Autowired
    RunnerService runners;

    @Autowired
    UserService users;

    @Autowired
    MetricService metrics;

    @Autowired
    KafkaMetricsListener listener;

    @Autowired
    KafkaContainer kafka;

    private final AtomicReference<String> published = new AtomicReference<>("");

    @BeforeEach
    void dns() {
        when(dns.method()).thenReturn(VerificationMethod.DNS);
        when(dns.read(anyString())).thenAnswer(call -> List.of(published.get()));
    }

    @Test
    void storesBatchesFromKafkaAndSkipsOnesFromTheWrongRunner() throws Exception {
        UUID user = users.signIn("user_9201", "kafka", null).getId();
        TargetService.NewChallenge challenge = targets.start(user, "kafka.example.com", VerificationMethod.DNS);
        published.set(challenge.challenge());
        targets.verify(user, challenge.target().getId());
        Runner runner = runners.pair(user, "laptop").runner();
        Run run = runs.start(user, plans.create(user, PLAN, PlanSource.MANUAL).getId(), null);
        runs.claimNext(runner.getId(), user);
        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.RUNNING, null));
        long now = Instant.now().getEpochSecond();
        SecondMetrics row = new SecondMetrics(now, SecondMetrics.ALL, 9, 0, 1, 2, 3, 4, 5, 6);

        try (KafkaProducer<String, String> producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
            producer.send(record(new RunMetricsBatch(run.getId().toString(), UUID.randomUUID().toString(), List.of(row)))).get();
            producer.send(new ProducerRecord<>(RunMetricsBatch.TOPIC, run.getId().toString(), "not json")).get();
            producer.send(record(new RunMetricsBatch(run.getId().toString(), runner.getId().toString(), List.of(row)))).get();
        }

        waitFor(() -> listener.stored() >= 1, Duration.ofSeconds(60));
        assertThat(metrics.history(user, run.getId(), SecondMetrics.ALL))
                .singleElement().extracting(SecondMetrics::samples).isEqualTo(9L);
        assertThat(listener.skipped()).isEqualTo(2);
    }

    private static ProducerRecord<String, String> record(RunMetricsBatch batch) {
        return new ProducerRecord<>(RunMetricsBatch.TOPIC, batch.runId(), JSON.writeValueAsString(batch));
    }

    private static void waitFor(BooleanSupplier condition, Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            Thread.sleep(200);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Broker {
        @Bean
        @ServiceConnection
        KafkaContainer kafka() {
            return new KafkaContainer("apache/kafka:4.1.1");
        }
    }
}
