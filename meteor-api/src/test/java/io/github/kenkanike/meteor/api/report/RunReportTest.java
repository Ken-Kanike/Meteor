package io.github.kenkanike.meteor.api.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import io.github.kenkanike.meteor.api.ai.TestAiKeys;
import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.ai.FakeAiServer;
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
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RunReportTest {

    static final String PLAN = """
            {"name": "Report", "load": {"users": 10, "rampUpSeconds": 0, "holdSeconds": 30},
             "scenarios": [{"name": "s", "weight": 1, "steps": [
               {"name": "Home", "method": "GET", "url": "https://report.example.com/"}]}],
             "criteria": [{"metric": "ERROR_RATE_PERCENT", "max": 1}]}
            """;

    static final FakeAiServer AI = start();

    static FakeAiServer start() {
        try {
            return new FakeAiServer();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void ai(DynamicPropertyRegistry registry) {
        registry.add("meteor.ai.gemini.base-url", () -> AI.baseUrl("gemini"));
    }

    @org.junit.jupiter.api.AfterEach
    void forgetKeys() {
        TestAiKeys.clear();
    }

    @AfterAll
    static void stop() {
        AI.close();
    }

    @MockitoBean
    DnsChallengeSource dns;

    @Autowired
    ReportService reports;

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

    private final AtomicReference<String> published = new AtomicReference<>("");

    @BeforeEach
    void dns() {
        when(dns.method()).thenReturn(VerificationMethod.DNS);
        when(dns.read(anyString())).thenAnswer(call -> List.of(published.get()));
    }

    private record Finished(UUID user, Run run) {
    }

    private Finished finishedRun(long seed) {
        UUID user = users.signIn("user_" + seed, "rep" + seed, null).getId();
        TestAiKeys.sendGeminiKey();
        TargetService.NewChallenge challenge = targets.start(user, "report.example.com", VerificationMethod.DNS);
        published.set(challenge.challenge());
        targets.verify(user, challenge.target().getId());
        Runner runner = runners.pair(user, "laptop").runner();
        Run run = runs.start(user, plans.create(user, PLAN, PlanSource.MANUAL).getId(), null);
        runs.claimNext(runner.getId(), user);
        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.RUNNING, null));
        long now = Instant.now().getEpochSecond() - 30;
        List<SecondMetrics> rows = new ArrayList<>();
        for (int s = 0; s < 20; s++) {
            rows.add(new SecondMetrics(now + s, SecondMetrics.ALL, 50, s == 10 ? 5 : 0, 40, 80, 100, 150, 200, 5000));
            rows.add(new SecondMetrics(now + s, "Home", 50, s == 10 ? 5 : 0, 40, 80, 100, 150, 200, 5000));
        }
        metrics.ingest(runner.getId(), run.getId(), rows);
        runs.report(runner.getId(), run.getId(), new RunService.StatusReport(RunService.StatusReport.State.FINISHED, null));
        return new Finished(user, run);
    }

    @Test
    void writesAReportWhoseNumbersComeFromTheFactsAndReusesIt() {
        Finished f = finishedRun(9301);
        AI.reply("gemini", "## Summary\n\nThe run sent 1000 requests with up to 10 users and p95 stayed at 100 ms.");
        int before = AI.prompts.size();

        AiReport report = reports.report(f.user(), f.run().getId());
        AiReport again = reports.report(f.user(), f.run().getId());

        assertThat(report.getModel()).isEqualTo("gemini-2.5-flash");
        assertThat(report.getBodyMd()).contains("1000 requests");
        assertThat(report.getFactsJson()).contains("\"samples\":1000").contains("ERROR_RATE_PERCENT");
        assertThat(again.getId()).isEqualTo(report.getId());
        assertThat(AI.prompts.size() - before).isEqualTo(1);
        assertThat(reports.latest(f.user(), f.run().getId()).getId()).isEqualTo(report.getId());
    }

    @Test
    void usesTheTemplateWhenTheAiKeepsInventingNumbers() {
        Finished f = finishedRun(9302);
        AI.reply("gemini", "Latency hit 4321 ms.");
        AI.reply("gemini", "Still 4321 ms.");

        AiReport report = reports.report(f.user(), f.run().getId());

        assertThat(report.getModel()).isEqualTo(ReportService.TEMPLATE_MODEL);
        assertThat(report.getBodyMd()).contains("The run sent 1000 requests").contains("Pass rule ERROR_RATE_PERCENT")
                .doesNotContain("4321");
        assertThat(AI.prompts.get(AI.prompts.size() - 1)).contains("numbers that are not in the facts: 4321");
    }

    @Test
    void waitsForTheRunToEndAndHidesOtherUsersRuns() {
        Finished f = finishedRun(9303);
        UUID stranger = users.signIn("user_9399", "stranger3", null).getId();

        assertThatThrownBy(() -> reports.report(stranger, f.run().getId())).hasMessageContaining("run");
        assertThatThrownBy(() -> reports.latest(f.user(), f.run().getId())).hasMessageContaining("report");
    }

    @Test
    void writesTheReportAgainWithAiOnceAKeyComesWithTheRequest() {
        Finished f = finishedRun(9310);
        TestAiKeys.clear();
        AiReport plain = reports.report(f.user(), f.run().getId());
        assertThat(plain.getModel()).isEqualTo("meteor-template");

        TestAiKeys.sendGeminiKey();
        AI.reply("gemini", "## Summary\n\nThe run sent 1000 requests with up to 10 users and p95 stayed at 100 ms.");
        AiReport better = reports.report(f.user(), f.run().getId());

        assertThat(better.getModel()).isEqualTo("gemini-2.5-flash");
        assertThat(reports.latest(f.user(), f.run().getId()).getId()).isEqualTo(better.getId());
    }
}
