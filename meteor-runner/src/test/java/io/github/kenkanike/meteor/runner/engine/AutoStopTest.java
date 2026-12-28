package io.github.kenkanike.meteor.runner.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.jmeter.JmeterPlanConverter;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import io.github.kenkanike.meteor.core.plan.HttpMethod;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.Scenario;
import io.github.kenkanike.meteor.core.plan.Step;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import io.github.kenkanike.meteor.runner.metrics.MetricsCollector;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.jorphan.collections.HashTree;
import org.junit.jupiter.api.Test;

class AutoStopTest {

    private static List<SecondMetrics> second(long samples, long errors) {
        SecondMetrics row = new SecondMetrics(1, "a", samples, errors, 1, 1, 1, 1, 1, 0);
        return List.of(row, SecondMetrics.totalOf(1, List.of(row)));
    }

    @Test
    void passesRowsOnAndTriggersOnlyAfterTheWindow() {
        List<List<SecondMetrics>> passed = new ArrayList<>();
        AutoStop autoStop = new AutoStop(new RunCaps(10, 60, 50, 2), passed::add);

        autoStop.accept(second(10, 9));
        assertThat(autoStop.triggered()).isFalse();
        autoStop.accept(second(10, 9));

        assertThat(autoStop.triggered()).isTrue();
        assertThat(passed).hasSize(2);
    }

    @Test
    void stopsARealRunAgainstAFailingSite() throws Exception {
        try (LocalTarget target = new LocalTarget()) {
            Step fail = new Step("Broken", HttpMethod.GET, URI.create(target.url("/fail")), Map.of(), null, 20);
            MeteorPlan plan = new MeteorPlan("Failing", List.of(new Scenario("s", 1, List.of(fail))),
                    new LoadProfile(2, 0, 60), List.of());
            HashTree tree = JmeterPlanConverter.toTestTree(plan, "Meteor/test (run 5)");
            AutoStop autoStop = new AutoStop(new RunCaps(10, 120, 50, 2), rows -> { });
            tree.add(tree.getArray()[0], new MetricsCollector(autoStop));
            HeadlessRun run = new HeadlessRun(tree);
            autoStop.attach(run);

            HeadlessRun.RunOutcome outcome = run.run();

            assertThat(autoStop.triggered()).isTrue();
            assertThat(outcome.stoppedEarly()).isTrue();
            assertThat(outcome.stopReason()).contains("more than 50% of requests failed for 2 seconds");
            assertThat(outcome.duration()).isLessThan(Duration.ofSeconds(30));
        }
    }
}
