package io.github.kenkanike.meteor.api.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.metric.MetricService;
import io.github.kenkanike.meteor.api.plan.PlanService;
import io.github.kenkanike.meteor.api.plan.PlanSource;
import io.github.kenkanike.meteor.api.run.Run;
import io.github.kenkanike.meteor.api.run.RunService;
import io.github.kenkanike.meteor.api.runner.Runner;
import io.github.kenkanike.meteor.api.runner.RunnerService;
import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import io.github.kenkanike.meteor.api.target.DnsChallengeSource;
import io.github.kenkanike.meteor.api.target.TargetService;
import io.github.kenkanike.meteor.api.target.VerificationMethod;
import io.github.kenkanike.meteor.api.user.AppUser;
import io.github.kenkanike.meteor.api.user.UserService;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LiveStreamTest {

    static final String PLAN = """
            {"name": "Live", "load": {"users": 5, "rampUpSeconds": 0, "holdSeconds": 30},
             "scenarios": [{"name": "s", "weight": 1, "steps": [
               {"name": "Home", "method": "GET", "url": "https://live.example.com/"}]}]}
            """;

    @MockitoBean
    DnsChallengeSource dns;

    @Autowired
    MockMvc mvc;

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
    LiveResults live;

    private final AtomicReference<String> published = new AtomicReference<>("");

    @BeforeEach
    void dns() {
        when(dns.method()).thenReturn(VerificationMethod.DNS);
        when(dns.read(anyString())).thenAnswer(call -> List.of(published.get()));
    }

    @Test
    void streamsStatusAndMetricsUntilTheRunEnds() throws Exception {
        AppUser user = users.signIn(9001, "watcher", null);
        TargetService.NewChallenge challenge = targets.start(user.getId(), "live.example.com", VerificationMethod.DNS);
        published.set(challenge.challenge());
        targets.verify(user.getId(), challenge.target().getId());
        UUID plan = plans.create(user.getId(), PLAN, PlanSource.MANUAL).getId();
        Runner runner = runners.pair(user.getId(), "laptop").runner();
        Run run = runs.start(user.getId(), plan, null);
        runs.claimNext(runner.getId(), user.getId());
        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.RUNNING, null));

        MvcResult result = mvc.perform(get("/api/v1/runs/" + run.getId() + "/live").with(oauth2Login().oauth2User(me(user))))
                .andExpect(request().asyncStarted())
                .andReturn();
        assertThat(live.watching(run.getId())).isEqualTo(1);

        long now = Instant.now().getEpochSecond();
        metrics.ingest(runner.getId(), run.getId(), List.of(new SecondMetrics(now, SecondMetrics.ALL, 7, 0, 1, 2, 3, 4, 5, 6)));
        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.FINISHED, null));

        String body = result.getResponse().getContentAsString();
        assertThat(body).contains("event:status").contains("RUNNING")
                .contains("event:metrics").contains("\"samples\":7")
                .contains("DONE");
        assertThat(live.watching(run.getId())).isZero();
    }

    @Test
    void otherUsersCannotWatchARun() throws Exception {
        AppUser owner = users.signIn(9002, "owner", null);
        AppUser stranger = users.signIn(9003, "stranger", null);
        TargetService.NewChallenge challenge = targets.start(owner.getId(), "live.example.com", VerificationMethod.DNS);
        published.set(challenge.challenge());
        targets.verify(owner.getId(), challenge.target().getId());
        Run run = runs.start(owner.getId(), plans.create(owner.getId(), PLAN, PlanSource.MANUAL).getId(), null);

        mvc.perform(get("/api/v1/runs/" + run.getId() + "/live").with(oauth2Login().oauth2User(me(stranger))))
                .andExpect(status().isNotFound());
    }

    @Test
    void limitsOpenStreamsPerUser() {
        UUID user = UUID.randomUUID();
        for (int i = 0; i < LiveResults.MAX_STREAMS_PER_USER; i++) {
            live.open(user, UUID.randomUUID());
        }

        assertThatThrownBy(() -> live.open(user, UUID.randomUUID())).isInstanceOf(IllegalStateException.class);
    }

    private static MeteorPrincipal me(AppUser user) {
        return new MeteorPrincipal(user.getId(), user.getLogin(), new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("OAUTH2_USER")), Map.of("login", user.getLogin()), "login"));
    }
}
