package io.github.kenkanike.meteor.core.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlanRulesTest {

    private static Step step(String url) {
        return new Step("call", HttpMethod.GET, URI.create(url), null, null, 0);
    }

    @Test
    void stepNeedsAnAbsoluteHttpUrl() {
        assertThatThrownBy(() -> step("/relative")).isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> step("ftp://example.com/file")).hasMessageContaining("http or https");
        assertThat(step("HTTPS://Example.COM/a").host()).isEqualTo("example.com");
    }

    @Test
    void stepThinkTimeIsBounded() {
        URI url = URI.create("https://example.com/");
        assertThatThrownBy(() -> new Step("a", HttpMethod.GET, url, Map.of(), null, -1))
                .isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> new Step("a", HttpMethod.GET, url, Map.of(), null, Step.MAX_THINK_TIME_MS + 1))
                .isInstanceOf(PlanValidationException.class);
        assertThat(new Step("a", HttpMethod.GET, url, null, null, Step.MAX_THINK_TIME_MS).headers()).isEmpty();
    }

    @Test
    void scenarioNeedsStepsAndAFairWeight() {
        assertThatThrownBy(() -> new Scenario("s", 1, List.of())).isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> new Scenario("s", 0, List.of(step("https://example.com/"))))
                .isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> new Scenario("s", 101, List.of(step("https://example.com/"))))
                .isInstanceOf(PlanValidationException.class);
    }

    @Test
    void scenarioNamesMustBeUnique() {
        Scenario a = new Scenario("same", 1, List.of(step("https://example.com/")));
        Scenario b = new Scenario("same", 2, List.of(step("https://example.com/b")));
        LoadProfile load = new LoadProfile(1, 0, 1);

        assertThatThrownBy(() -> new MeteorPlan("p", List.of(a, b), load, null))
                .hasMessageContaining("unique");
    }

    @Test
    void loadProfileRules() {
        assertThatThrownBy(() -> new LoadProfile(0, 0, 1)).isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> new LoadProfile(1, -1, 1)).isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> new LoadProfile(1, 0, 0)).isInstanceOf(PlanValidationException.class);
    }

    @Test
    void passCriterionRules() {
        assertThatThrownBy(() -> new PassCriterion(null, 1)).isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> new PassCriterion(PassCriterion.Metric.P95_MS, -1))
                .isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> new PassCriterion(PassCriterion.Metric.ERROR_RATE_PERCENT, 101))
                .isInstanceOf(PlanValidationException.class);
        assertThat(new PassCriterion(PassCriterion.Metric.P99_MS, 2000).max()).isEqualTo(2000);
    }

    @Test
    void planCopiesItsListsSoCallersCannotChangeIt() {
        java.util.ArrayList<Scenario> scenarios = new java.util.ArrayList<>();
        scenarios.add(new Scenario("s", 1, List.of(step("https://example.com/"))));
        MeteorPlan plan = new MeteorPlan("p", scenarios, new LoadProfile(1, 0, 1), null);

        scenarios.clear();

        assertThat(plan.scenarios()).hasSize(1);
        assertThat(plan.criteria()).isEmpty();
    }
}
