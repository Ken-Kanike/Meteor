package io.github.kenkanike.meteor.runner.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.jmeter.JmeterPlanConverter;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import io.github.kenkanike.meteor.core.plan.HttpMethod;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.Scenario;
import io.github.kenkanike.meteor.core.plan.Step;
import io.github.kenkanike.meteor.runner.metrics.MetricsCollector;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.jorphan.collections.HashTree;
import org.junit.jupiter.api.Test;

class MeasuredRunTest {

    @Test
    void collectorSeesEveryRequestAndCountsFailures() throws Exception {
        try (LocalTarget target = new LocalTarget()) {
            Step ok = new Step("Good", HttpMethod.GET, URI.create(target.url("/ok")), Map.of(), null, 20);
            Step fail = new Step("Bad", HttpMethod.GET, URI.create(target.url("/fail")), Map.of(), null, 20);
            MeteorPlan plan = new MeteorPlan("Mixed", List.of(new Scenario("Mixed", 1, List.of(ok, fail))),
                    new LoadProfile(2, 0, 2), List.of());
            HashTree tree = JmeterPlanConverter.toTestTree(plan, "Meteor/test (run 4)");
            List<SecondMetrics> rows = new CopyOnWriteArrayList<>();
            tree.add(tree.getArray()[0], new MetricsCollector(rows::addAll));

            new HeadlessRun(tree).run();

            long good = rows.stream().filter(r -> r.label().equals("Good")).mapToLong(SecondMetrics::samples).sum();
            long bad = rows.stream().filter(r -> r.label().equals("Bad")).mapToLong(SecondMetrics::samples).sum();
            long badErrors = rows.stream().filter(r -> r.label().equals("Bad")).mapToLong(SecondMetrics::errors).sum();
            long total = rows.stream().filter(r -> r.label().equals(SecondMetrics.ALL))
                    .mapToLong(SecondMetrics::samples).sum();

            assertThat(good).isPositive();
            assertThat(badErrors).isEqualTo(bad).isPositive();
            assertThat(total).isEqualTo(good + bad).isEqualTo(target.hits());
        }
    }
}
