package io.github.kenkanike.meteor.api.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.plan.PlanSource;
import io.github.kenkanike.meteor.api.plan.PlanService;
import io.github.kenkanike.meteor.api.runner.Runner;
import io.github.kenkanike.meteor.api.runner.RunnerService;
import io.github.kenkanike.meteor.api.target.DnsChallengeSource;
import io.github.kenkanike.meteor.api.target.TargetService;
import io.github.kenkanike.meteor.api.target.VerificationMethod;
import io.github.kenkanike.meteor.api.user.UserService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RunLifecycleTest {

    static final String PLAN = """
            {"name": "Shop", "load": {"users": 20, "rampUpSeconds": 10, "holdSeconds": 60},
             "scenarios": [{"name": "s", "weight": 1, "steps": [
               {"name": "Home", "method": "GET", "url": "https://shop.example.com/"}]}]}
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

    private final AtomicReference<String> published = new AtomicReference<>("");

    @BeforeEach
    void dnsPublishesTheLatestChallenge() {
        when(dns.method()).thenReturn(VerificationMethod.DNS);
        when(dns.read(anyString())).thenAnswer(call -> List.of(published.get()));
    }

    private UUID user(long githubId) {
        return users.signIn(githubId, "r" + githubId, null).getId();
    }

    private void verify(UUID user, String host) {
        TargetService.NewChallenge started = targets.start(user, host, VerificationMethod.DNS);
        published.set(started.challenge());
        targets.verify(user, started.target().getId());
    }

    @Test
    void aRunGoesFromQueuedToDoneThroughItsRunner() {
        UUID user = user(7001);
        verify(user, "shop.example.com");
        UUID planId = plans.create(user, PLAN, PlanSource.MANUAL).getId();
        Runner runner = runners.pair(user, "laptop").runner();

        Run run = runs.start(user, planId, null);
        assertThat(run.getStatus()).isEqualTo(RunStatus.QUEUED);

        Optional<RunJob> job = runs.claimNext(runner.getId(), user);
        assertThat(job).isPresent();
        assertThat(job.get().hosts()).containsExactly("shop.example.com");
        assertThat(job.get().kind()).isEqualTo(RunJob.Kind.PLAN);
        assertThat(job.get().manifest().split("\\.")).hasSize(3);
        assertThat(runs.claimNext(runner.getId(), user)).isEmpty();

        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.RUNNING, null));
        assertThat(runs.shouldStop(runner.getId(), run.getId())).isFalse();
        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.FINISHED, null));

        Run done = runs.get(user, run.getId());
        assertThat(done.getStatus()).isEqualTo(RunStatus.DONE);
        assertThat(done.getStartedAt()).isNotNull();
        assertThat(done.getEndedAt()).isNotNull();
    }

    @Test
    void refusesToStartUntilEveryHostIsVerified() {
        UUID user = user(7002);
        UUID planId = plans.create(user, PLAN, PlanSource.MANUAL).getId();

        assertThatThrownBy(() -> runs.start(user, planId, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("shop.example.com is not verified");
    }

    @Test
    void allowsOneActiveRunPerUser() {
        UUID user = user(7003);
        verify(user, "shop.example.com");
        UUID planId = plans.create(user, PLAN, PlanSource.MANUAL).getId();
        runs.start(user, planId, null);

        assertThatThrownBy(() -> runs.start(user, planId, null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void stoppingAQueuedRunCancelsItAndARunningOneTellsTheRunner() {
        UUID user = user(7004);
        verify(user, "shop.example.com");
        UUID planId = plans.create(user, PLAN, PlanSource.MANUAL).getId();
        Runner runner = runners.pair(user, "laptop").runner();

        Run queued = runs.start(user, planId, null);
        assertThat(runs.stop(user, queued.getId()).getStatus()).isEqualTo(RunStatus.CANCELLED);

        Run second = runs.start(user, planId, null);
        runs.claimNext(runner.getId(), user);
        runs.report(runner.getId(), second.getId(), new RunService.StatusReport(RunService.StatusReport.State.RUNNING, null));
        assertThat(runs.stop(user, second.getId()).getStatus()).isEqualTo(RunStatus.STOPPING);
        assertThat(runs.shouldStop(runner.getId(), second.getId())).isTrue();
    }

    @Test
    void runnersOnlyGetTheirOwnersRuns() {
        UUID owner = user(7005);
        UUID other = user(7006);
        verify(owner, "shop.example.com");
        runs.start(owner, plans.create(owner, PLAN, PlanSource.MANUAL).getId(), null);
        Runner strangersRunner = runners.pair(other, "theirs").runner();

        assertThat(runs.claimNext(strangersRunner.getId(), other)).isEmpty();
    }
}
