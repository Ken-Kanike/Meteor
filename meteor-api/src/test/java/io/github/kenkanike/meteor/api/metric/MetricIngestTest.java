package io.github.kenkanike.meteor.api.metric;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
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
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@Import({TestcontainersConfiguration.class, MetricIngestTest.Events.class})
class MetricIngestTest {

    static final String PLAN = """
            {"name": "Shop", "load": {"users": 5, "rampUpSeconds": 0, "holdSeconds": 30},
             "scenarios": [{"name": "s", "weight": 1, "steps": [
               {"name": "Home", "method": "GET", "url": "https://metrics.example.com/"}]}]}
            """;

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
    Events events;

    private final AtomicReference<String> published = new AtomicReference<>("");

    @BeforeEach
    void dns() {
        when(dns.method()).thenReturn(VerificationMethod.DNS);
        when(dns.read(anyString())).thenAnswer(call -> List.of(published.get()));
    }

    private record Started(UUID user, Runner runner, Run run) {
    }

    private Started runningRun(long seed) {
        UUID user = users.signIn("user_" + seed, "m" + seed, null).getId();
        TargetService.NewChallenge challenge = targets.start(user, "metrics.example.com", VerificationMethod.DNS);
        published.set(challenge.challenge());
        targets.verify(user, challenge.target().getId());
        UUID plan = plans.create(user, PLAN, PlanSource.MANUAL).getId();
        Runner runner = runners.pair(user, "laptop").runner();
        Run run = runs.start(user, plan, null);
        runs.claimNext(runner.getId(), user);
        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.RUNNING, null));
        return new Started(user, runner, run);
    }

    private static SecondMetrics row(long second, String label, long samples) {
        return new SecondMetrics(second, label, samples, 1, 10, 20, 30, 40, 50, 1000);
    }

    @Test
    void storesRowsReplacesResentSecondsAndPublishesThem() {
        Started s = runningRun(8001);
        long now = Instant.now().getEpochSecond();

        metrics.ingest(s.runner().getId(), s.run().getId(),
                List.of(row(now, "Home", 10), row(now, SecondMetrics.ALL, 10)));
        metrics.ingest(s.runner().getId(), s.run().getId(), List.of(row(now, SecondMetrics.ALL, 12)));

        List<SecondMetrics> totals = metrics.history(s.user(), s.run().getId(), SecondMetrics.ALL);
        assertThat(totals).singleElement().extracting(SecondMetrics::samples).isEqualTo(12L);
        assertThat(metrics.history(s.user(), s.run().getId(), null)).hasSize(2);
        assertThat(events.received).anyMatch(e -> e.runId().equals(s.run().getId()) && e.userId().equals(s.user()));
    }

    @Test
    void onlyTheRunsOwnRunnerMaySendAndOnlyWhileItRuns() {
        Started s = runningRun(8002);
        Runner other = runners.pair(s.user(), "desktop").runner();
        long now = Instant.now().getEpochSecond();

        assertThatThrownBy(() -> metrics.ingest(other.getId(), s.run().getId(), List.of(row(now, "Home", 1))))
                .hasMessageContaining("run");

        runs.report(s.runner().getId(), s.run().getId(),
                new RunService.StatusReport(RunService.StatusReport.State.FINISHED, null));
        assertThatThrownBy(() -> metrics.ingest(s.runner().getId(), s.run().getId(), List.of(row(now, "Home", 1))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesRowsDatedInTheFutureAndTrimsLongLabels() {
        Started s = runningRun(8003);
        long now = Instant.now().getEpochSecond();

        assertThatThrownBy(() -> metrics.ingest(s.runner().getId(), s.run().getId(),
                List.of(row(now + 3600, "Home", 1)))).hasMessageContaining("future");

        metrics.ingest(s.runner().getId(), s.run().getId(), List.of(row(now, "x".repeat(300), 1)));
        assertThat(metrics.history(s.user(), s.run().getId(), null))
                .singleElement().extracting(r -> r.label().length()).isEqualTo(MetricService.MAX_LABEL);
    }

    @Test
    void otherUsersCannotReadARunsResults() {
        Started s = runningRun(8004);
        UUID stranger = users.signIn("user_8099", "stranger", null).getId();

        assertThatThrownBy(() -> metrics.history(stranger, s.run().getId(), null)).hasMessageContaining("run");
    }

    @TestConfiguration
    static class Events {
        final List<MetricsReceived> received = new CopyOnWriteArrayList<>();

        @EventListener
        void on(MetricsReceived event) {
            received.add(event);
        }
    }
}
