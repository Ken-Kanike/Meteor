package io.github.kenkanike.meteor.api.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.api.TestSecrets;
import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.settings.AiKeyService;
import io.github.kenkanike.meteor.api.ai.FakeAiServer;
import io.github.kenkanike.meteor.api.plan.PlanService;
import io.github.kenkanike.meteor.api.plan.PlanSource;
import io.github.kenkanike.meteor.api.user.UserService;
import io.github.kenkanike.meteor.core.jmeter.JmeterPlanConverter;
import io.github.kenkanike.meteor.core.jmeter.JmxFiles;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class JmxExplainTest {

    static final String PLAN = """
            {"name": "Legacy", "load": {"users": 30, "rampUpSeconds": 15, "holdSeconds": 120},
             "scenarios": [{"name": "checkout", "weight": 1, "steps": [
               {"name": "Cart", "method": "GET", "url": "https://legacy.example.com/cart?session_id=abc123secret",
                "thinkTimeMs": 700}]}]}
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
        registry.add("meteor.secrets.key", TestSecrets::randomKey);
        registry.add("meteor.ai.gemini.base-url", () -> AI.baseUrl("gemini"));
    }

    @AfterAll
    static void stop() {
        AI.close();
    }

    @Autowired
    JmxExplainService explanations;

    @Autowired
    PlanService plans;

    @Autowired
    UserService users;

    @Autowired
    AiKeyService aiKeys;

    @Test
    void explainsAnImportedFileFromARedactedOutlineAndReusesTheAnswer() {
        UUID user = users.signIn("user_9401", "jmx", null).getId();
        aiKeys.save(user, "gemini", TestSecrets.API_KEY);
        String jmx = JmxFiles.write(JmeterPlanConverter.toTestTree(PlanJson.read(PLAN), "Meteor/test"));
        UUID planId = plans.importJmx(user, "Legacy", jmx).plan().getId();
        AI.reply("gemini", "## What this test does\n\nIt opens the cart.");

        AiReport first = explanations.explain(user, planId);
        AiReport second = explanations.explain(user, planId);

        assertThat(first.getBodyMd()).contains("opens the cart");
        assertThat(second.getId()).isEqualTo(first.getId());
        String prompt = AI.prompts.get(AI.prompts.size() - 1);
        assertThat(prompt).contains("ThreadGroup").contains("legacy.example.com").doesNotContain("abc123secret");
    }

    @Test
    void refusesPlansThatWereNotImportedFromJmx() {
        UUID user = users.signIn("user_9402", "json", null).getId();
        aiKeys.save(user, "gemini", TestSecrets.API_KEY);
        UUID planId = plans.create(user, PLAN, PlanSource.MANUAL).getId();

        assertThatThrownBy(() -> explanations.explain(user, planId)).hasMessageContaining(".jmx");
    }
}
