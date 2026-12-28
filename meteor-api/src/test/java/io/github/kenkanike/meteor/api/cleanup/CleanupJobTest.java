package io.github.kenkanike.meteor.api.cleanup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.metric.MetricService;
import io.github.kenkanike.meteor.api.metric.RunMetricStore;
import io.github.kenkanike.meteor.api.plan.PlanService;
import io.github.kenkanike.meteor.api.plan.PlanSource;
import io.github.kenkanike.meteor.api.run.Run;
import io.github.kenkanike.meteor.api.run.RunRepository;
import io.github.kenkanike.meteor.api.run.RunService;
import io.github.kenkanike.meteor.api.run.RunStatus;
import io.github.kenkanike.meteor.api.runner.Runner;
import io.github.kenkanike.meteor.api.runner.RunnerService;
import io.github.kenkanike.meteor.api.target.DnsChallengeSource;
import io.github.kenkanike.meteor.api.target.TargetService;
import io.github.kenkanike.meteor.api.target.VerificationMethod;
import io.github.kenkanike.meteor.api.user.UserService;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@Import({TestcontainersConfiguration.class, CleanupJobTest.ClockConfig.class})
class CleanupJobTest {

    static final String PLAN = """
            {"name": "Old", "load": {"users": 5, "rampUpSeconds": 0, "holdSeconds": 60},
             "scenarios": [{"name": "s", "weight": 1, "steps": [
               {"name": "Home", "method": "GET", "url": "https://old.example.com/"}]}]}
            """;

    @MockitoBean
    DnsChallengeSource dns;

    @Autowired
    CleanupJob cleanup;

    @Autowired
    RunService runs;

    @Autowired
    RunRepository runRepository;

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
    RunMetricStore store;

    @Autowired
    MovableClock clock;

    private final AtomicReference<String> published = new AtomicReference<>("");

    @BeforeEach
    void setUp() {
        clock.reset();
        when(dns.method()).thenReturn(VerificationMethod.DNS);
        when(dns.read(anyString())).thenAnswer(call -> List.of(published.get()));
    }

    private UUID verifiedUser(long githubId) {
        UUID user = users.signIn(githubId, "c" + githubId, null).getId();
        TargetService.NewChallenge challenge = targets.start(user, "old.example.com", VerificationMethod.DNS);
        published.set(challenge.challenge());
        targets.verify(user, challenge.target().getId());
        return user;
    }

    @Test
    void cancelsUnclaimedRunsAndFailsRunsWhoseRunnerWentAway() {
        UUID first = verifiedUser(9101);
        Run queued = runs.start(first, plans.create(first, PLAN, PlanSource.MANUAL).getId(), null);
        UUID second = verifiedUser(9102);
        Runner runner = runners.pair(second, "laptop").runner();
        Run running = runs.start(second, plans.create(second, PLAN, PlanSource.MANUAL).getId(), null);
        runs.claimNext(runner.getId(), second);
        runs.report(runner.getId(), running.getId(), new RunService.StatusReport(RunService.StatusReport.State.RUNNING, null));

        clock.advance(Duration.ofMinutes(30));
        cleanup.endStaleRuns();
        assertThat(runRepository.findById(queued.getId()).orElseThrow().getStatus()).isEqualTo(RunStatus.QUEUED);

        clock.advance(Duration.ofMinutes(45));
        cleanup.endStaleRuns();
        assertThat(runRepository.findById(queued.getId()).orElseThrow().getStatus()).isEqualTo(RunStatus.CANCELLED);
        assertThat(runRepository.findById(running.getId()).orElseThrow().getStatus()).isEqualTo(RunStatus.FAILED);
    }

    @Test
    void removesOldPerRequestRowsButKeepsTotals() {
        UUID user = verifiedUser(9103);
        Runner runner = runners.pair(user, "laptop").runner();
        Run run = runs.start(user, plans.create(user, PLAN, PlanSource.MANUAL).getId(), null);
        runs.claimNext(runner.getId(), user);
        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.RUNNING, null));
        long now = clock.instant().getEpochSecond();
        metrics.ingest(runner.getId(), run.getId(), List.of(
                new SecondMetrics(now, "Home", 3, 0, 1, 2, 3, 4, 5, 6),
                new SecondMetrics(now, SecondMetrics.ALL, 3, 0, 1, 2, 3, 4, 5, 6)));

        clock.advance(Duration.ofDays(31));
        cleanup.pruneRequestRows();

        assertThat(store.find(run.getId(), null)).extracting(SecondMetrics::label).containsExactly(SecondMetrics.ALL);
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MovableClock movableClock() {
            return new MovableClock();
        }
    }

    static class MovableClock extends Clock {
        private volatile Instant now = Instant.now();

        void reset() {
            now = Instant.now();
        }

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
