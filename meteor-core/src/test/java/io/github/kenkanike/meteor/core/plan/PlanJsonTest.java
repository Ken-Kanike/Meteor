package io.github.kenkanike.meteor.core.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class PlanJsonTest {

    private static String resource(String path) throws IOException {
        try (InputStream in = PlanJsonTest.class.getResourceAsStream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void readsAValidPlan() throws IOException {
        MeteorPlan plan = PlanJson.read(resource("/plans/checkout.json"));

        assertThat(plan.name()).isEqualTo("Checkout flow");
        assertThat(plan.scenarios()).hasSize(2);
        assertThat(plan.scenarios().get(0).steps().get(1).method()).isEqualTo(HttpMethod.POST);
        assertThat(plan.load().totalSeconds()).isEqualTo(420);
        assertThat(plan.criteria()).extracting(PassCriterion::metric)
                .containsExactly(PassCriterion.Metric.P95_MS, PassCriterion.Metric.ERROR_RATE_PERCENT);
        assertThat(plan.hosts()).containsExactlyInAnyOrder("shop.example.com", "www.example.com");
    }

    @Test
    void writesAndReadsBackTheSamePlan() throws IOException {
        MeteorPlan plan = PlanJson.read(resource("/plans/checkout.json"));

        assertThat(PlanJson.read(PlanJson.write(plan))).isEqualTo(plan);
    }

    @Test
    void rejectsUnknownFields() {
        String json = """
                {"name": "x", "load": {"users": 1, "rampUpSeconds": 0, "holdSeconds": 1},
                 "scenarios": [{"name": "s", "weight": 1, "steps": [{"name": "a", "method": "GET", "url": "https://example.com/"}]}],
                 "script": "rm -rf /"}
                """;

        assertThatThrownBy(() -> PlanJson.read(json)).isInstanceOf(PlanValidationException.class);
    }

    @Test
    void reportsBrokenRulesWithTheirOwnMessage() {
        String json = """
                {"name": "x", "load": {"users": 0, "rampUpSeconds": 0, "holdSeconds": 1},
                 "scenarios": [{"name": "s", "weight": 1, "steps": [{"name": "a", "method": "GET", "url": "https://example.com/"}]}]}
                """;

        assertThatThrownBy(() -> PlanJson.read(json))
                .isInstanceOf(PlanValidationException.class)
                .hasMessage("load needs at least one user");
    }

    @Test
    void rejectsEmptyAndMalformedJson() {
        assertThatThrownBy(() -> PlanJson.read(" ")).isInstanceOf(PlanValidationException.class);
        assertThatThrownBy(() -> PlanJson.read("{not json")).isInstanceOf(PlanValidationException.class);
    }

    @Test
    void schemaFileShipsWithTheLibrary() throws IOException {
        assertThat(resource("/schema/meteor-plan.schema.json")).contains("\"title\": \"Meteor plan\"");
    }
}
