package io.github.kenkanike.meteor.api.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlanDraftServiceTest {

    static final String SPEC = """
            openapi: 3.0.3
            info: {title: Shop}
            servers: [{url: "https://shop.example.com/api"}]
            paths:
              /products:
                get:
                  summary: List products
                  parameters:
                    - {name: X-Api-Key, in: header, example: live-key-value}
              /products/{id}:
                get: {summary: One product}
            """;

    static final String GOOD = """
            {"name": "Browse", "scenarios": [{"name": "browse", "weight": 100, "steps": [
              {"name": "List", "method": "GET", "url": "https://shop.example.com/api/products", "thinkTimeMs": 1000},
              {"name": "One", "method": "GET", "url": "https://shop.example.com/api/products/42", "thinkTimeMs": 800}]}],
             "criteria": [{"metric": "P95_MS", "max": 800}], "load": {"users": 9999, "rampUpSeconds": 0, "holdSeconds": 99999}}
            """;

    private static final java.util.UUID USER = java.util.UUID.randomUUID();

    private FakeAiServer fake;
    private PlanDraftService drafts;

    @BeforeEach
    void start() throws Exception {
        fake = new FakeAiServer();
        AiProperties properties = AiProperties.of(
                new AiProperties.Provider("gemini-test", fake.baseUrl("gemini")),
                new AiProperties.Provider("groq-test", fake.baseUrl("groq")), Duration.ofSeconds(5), 20);
        AiKeySource keys = user -> java.util.Map.of("gemini", "test-key");
        drafts = new PlanDraftService(new AiGateway(new AiConfig().aiProviders(properties), keys, Duration.ofSeconds(5)),
                new AiAllowance(properties, java.time.Clock.systemUTC()));
    }

    @AfterEach
    void stop() {
        fake.close();
    }

    @Test
    void acceptsAnAnswerThatFollowsThePromptAndLeavesTheLoadOut() {
        fake.reply("gemini", """
                {"name": "Cart", "scenarios": [{"name": "buy", "weight": 100, "steps": [
                  {"name": "Add", "method": "POST", "url": "https://shop.example.com/api/products",
                   "headers": {"Content-Type": "application/json"}, "body": {"id": 42}, "thinkTimeMs": 500}]}],
                 "criteria": [{"metric": "P95_MS", "max": 800}]}
                """);

        PlanDraftService.Draft draft = drafts.draft(USER,
                new PlanDraftService.DraftRequest(SPEC, null, "Add to cart", 5, 10, 20));

        MeteorPlan plan = PlanJson.read(draft.plan());
        assertThat(plan.load().users()).isEqualTo(5);
        assertThat(plan.load().holdSeconds()).isEqualTo(20);
        assertThat(plan.scenarios().get(0).steps().get(0).body()).isEqualTo("{\"id\":42}");
        assertThat(fake.prompts).hasSize(1);
    }

    @Test
    void draftsAPlanAndSetsTheLoadFromTheRequestNotTheModel() {
        fake.reply("gemini", "```json\n" + GOOD + "\n```");

        PlanDraftService.Draft draft = drafts.draft(USER, new PlanDraftService.DraftRequest(SPEC, null,
                "Shoppers browsing", 120, 30, 600));

        MeteorPlan plan = PlanJson.read(draft.plan());
        assertThat(plan.load().users()).isEqualTo(120);
        assertThat(plan.load().holdSeconds()).isEqualTo(600);
        assertThat(plan.hosts()).containsExactly("shop.example.com");
        assertThat(draft.notes()).anyMatch(n -> n.contains("Prove you own shop.example.com"));
        assertThat(draft.provider()).isEqualTo("gemini");
    }

    @Test
    void sendsARedactedOutlineInsteadOfTheWholeSpec() {
        fake.reply("gemini", GOOD);

        drafts.draft(USER, new PlanDraftService.DraftRequest(SPEC, null, null, null, null, null));

        assertThat(fake.prompts.get(0)).contains("GET /products | List products").doesNotContain("live-key-value");
    }

    @Test
    void asksAgainWhenTheFirstDraftCallsAnotherHost() {
        fake.reply("gemini", GOOD.replace("https://shop.example.com/api/products/42", "https://evil.example.org/x"));
        fake.reply("gemini", GOOD);

        PlanDraftService.Draft draft = drafts.draft(USER, new PlanDraftService.DraftRequest(SPEC, null, null, 10, 0, 60));

        assertThat(PlanJson.read(draft.plan()).hosts()).containsExactly("shop.example.com");
        assertThat(fake.prompts.get(1)).contains("previous answer was rejected");
    }

    @Test
    void givesUpAfterTwoBadAnswers() {
        fake.reply("gemini", "not json");
        fake.reply("gemini", "{}");

        assertThatThrownBy(() -> drafts.draft(USER, new PlanDraftService.DraftRequest(SPEC, null, null, 10, 0, 60)))
                .hasMessageContaining("broke a rule twice").hasMessageContaining("name must not be blank");
    }

    @Test
    void capsUsersAtTheHostedLimitAndNeedsAnAbsoluteBaseUrl() {
        fake.reply("gemini", GOOD);
        PlanDraftService.Draft draft = drafts.draft(USER, new PlanDraftService.DraftRequest(SPEC, null, null, 5000, 0, 60));
        assertThat(PlanJson.read(draft.plan()).load().users()).isEqualTo(500);

        String noServers = SPEC.replace("servers: [{url: \"https://shop.example.com/api\"}]\n", "");
        assertThatThrownBy(() -> drafts.draft(USER, new PlanDraftService.DraftRequest(noServers, null, null, 1, 0, 60)))
                .hasMessageContaining("base URL");
    }
}
