package io.github.kenkanike.meteor.api.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AiGatewayTest {

    private static final UUID USER = UUID.randomUUID();

    private FakeAiServer fake;
    private final Map<UUID, Map<String, String>> saved = new HashMap<>();

    @BeforeEach
    void start() throws Exception {
        fake = new FakeAiServer();
    }

    @AfterEach
    void stop() {
        fake.close();
    }

    private AiGateway gateway(boolean gemini, boolean groq) {
        Map<String, String> keys = new HashMap<>();
        if (gemini) {
            keys.put("gemini", "gemini-key-of-this-user");
        }
        if (groq) {
            keys.put("groq", "groq-key-of-this-user");
        }
        saved.put(USER, keys);
        AiProperties properties = AiProperties.of(
                new AiProperties.Provider("gemini-test", fake.baseUrl("gemini")),
                new AiProperties.Provider("groq-test", fake.baseUrl("groq")),
                Duration.ofSeconds(5), 20);
        return new AiGateway(new AiConfig().aiProviders(properties),
                user -> saved.getOrDefault(user, Map.of()), Duration.ofSeconds(5));
    }

    @Test
    void usesGeminiFirstWithThePersonsOwnKey() {
        fake.reply("gemini", "{\"ok\":true}");

        AiGateway.AiAnswer answer = gateway(true, true).ask(USER, "system", "user", true);

        assertThat(answer.text()).isEqualTo("{\"ok\":true}");
        assertThat(answer.provider()).isEqualTo("gemini");
        assertThat(fake.paths).containsExactly("/gemini/v1/chat/completions");
        assertThat(fake.prompts.get(0)).contains("json_object").contains("gemini-test");
        assertThat(fake.authorizations).containsExactly("Bearer gemini-key-of-this-user");
    }

    @Test
    void fallsBackToGroqWhenGeminiFails() {
        fake.reply("groq", "hello");

        AiGateway.AiAnswer answer = gateway(true, true).ask(USER, "system", "user", false);

        assertThat(answer.provider()).isEqualTo("groq");
        assertThat(answer.model()).isEqualTo("groq-test");
    }

    @Test
    void usesOnlyProvidersThePersonHasAKeyFor() {
        fake.reply("groq", "hello");
        AiGateway gateway = gateway(false, true);

        assertThat(gateway.available(USER)).isTrue();
        assertThat(gateway.ask(USER, "s", "u", false).provider()).isEqualTo("groq");
        assertThat(fake.paths).noneMatch(p -> p.startsWith("/gemini"));
        assertThat(gateway.states(USER)).containsEntry("gemini", "NO_KEY").containsEntry("groq", "CLOSED");
    }

    @Test
    void withoutKeysAiIsOffForThatPerson() {
        AiGateway off = gateway(false, false);

        assertThat(off.available(USER)).isFalse();
        assertThatThrownBy(() -> off.ask(USER, "s", "u", false))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessageContaining("Settings");
        assertThat(fake.paths).isEmpty();
    }

    @Test
    void skipsAProviderWhoseCircuitIsOpenForThatPersonOnly() {
        AiGateway gateway = gateway(true, true);
        for (int i = 0; i < 3; i++) {
            fake.reply("groq", "ok");
            gateway.ask(USER, "s", "u", false);
        }
        int geminiCalls = (int) fake.paths.stream().filter(p -> p.startsWith("/gemini")).count();
        fake.reply("groq", "ok");

        gateway.ask(USER, "s", "u", false);

        assertThat(gateway.states(USER)).containsEntry("gemini", "OPEN");
        assertThat(fake.paths.stream().filter(p -> p.startsWith("/gemini")).count()).isEqualTo(geminiCalls);

        UUID other = UUID.randomUUID();
        saved.put(other, Map.of("gemini", "gemini-key-of-another-user"));
        assertThat(gateway.states(other)).containsEntry("gemini", "CLOSED");
    }

    @Test
    void checksAKeyWithOneSmallRequest() {
        AiGateway gateway = gateway(false, false);
        fake.reply("gemini", "OK");

        assertThat(gateway.check("gemini", "key-to-try-0123456789")).isEmpty();
        assertThat(gateway.check("gemini", "key-to-try-0123456789")).isPresent();
    }

    @Test
    void saysWhyAKeyCheckFailedInsteadOfAlwaysBlamingTheKey() {
        AiGateway gateway = gateway(false, false);

        fake.fail("groq", 400, "{\"error\":{\"message\":\"retired\",\"type\":\"invalid_request_error\","
                + "\"code\":\"model_decommissioned\"}}");
        assertThat(gateway.check("groq", "k")).hasValueSatisfying(r -> assertThat(r).contains("no longer offers"));
        fake.fail("groq", 401, "{\"error\":{\"message\":\"Invalid API Key\",\"code\":\"invalid_api_key\"}}");
        assertThat(gateway.check("groq", "k")).hasValueSatisfying(r -> assertThat(r).contains("refused your key"));
        fake.fail("groq", 429, "{\"error\":{\"message\":\"slow down\"}}");
        assertThat(gateway.check("groq", "k")).hasValueSatisfying(r -> assertThat(r).contains("limit"));
        fake.fail("gemini", 400, "{\"error\":{\"message\":\"API key not valid. Please pass a valid API key.\"}}");
        assertThat(gateway.check("gemini", "k")).hasValueSatisfying(r -> assertThat(r).contains("refused your key"));
    }

    @Test
    void triesTheProviderThePersonChoseBeforeTheOthers() {
        gateway(true, true);
        AiKeySource choosesGroq = new AiKeySource() {
            @Override
            public Map<String, String> keysFor(UUID user) {
                return saved.get(user);
            }

            @Override
            public Optional<String> firstChoice(UUID user) {
                return Optional.of("groq");
            }
        };
        AiGateway gateway = new AiGateway(List.of(
                new AiProvider(AiVendor.GEMINI, "gemini-test", fake.baseUrl("gemini")),
                new AiProvider(AiVendor.GROQ, "groq-test", fake.baseUrl("groq"))), choosesGroq, Duration.ofSeconds(5));
        fake.reply("gemini", "from gemini");
        fake.reply("groq", "from groq");

        assertThat(gateway.ask(USER, "s", "u", false).text()).isEqualTo("from groq");
        assertThat(gateway.ask(USER, "s", "u", false).text()).isEqualTo("from gemini");
    }

    @Test
    void leavesOutSettingsThatSomeProvidersRefuse() {
        Map<String, String> keys = Map.of("anthropic", "key-1", "openai", "key-2");
        AiProvider claude = new AiProvider(AiVendor.ANTHROPIC, "claude-test", fake.baseUrl("anthropic"));
        AiProvider openai = new AiProvider(AiVendor.OPENAI, "gpt-test", fake.baseUrl("openai"));
        fake.reply("anthropic", "{}");
        fake.reply("openai", "{}");

        new AiGateway(List.of(claude), user -> keys, Duration.ofSeconds(5)).ask(USER, "s", "u", true);
        new AiGateway(List.of(openai), user -> keys, Duration.ofSeconds(5)).ask(USER, "s", "u", true);

        assertThat(fake.prompts.get(0)).doesNotContain("temperature").doesNotContain("response_format");
        assertThat(fake.prompts.get(1)).doesNotContain("temperature").contains("json_object");
    }

    @Test
    void tellsAnEmptyAccountFromABadKey() {
        assertThat(AiFailure.of(402, "")).isEqualTo(AiFailure.LIMIT_REACHED);
        assertThat(AiFailure.of(400, "Your credit balance is too low to access the Anthropic API"))
                .isEqualTo(AiFailure.LIMIT_REACHED);
        assertThat(AiFailure.of(403, "")).isEqualTo(AiFailure.KEY_REFUSED);
        assertThat(AiFailure.of(404, "")).isEqualTo(AiFailure.MODEL_UNAVAILABLE);
    }

    @Test
    void aReplacedKeyWorksAtOnceAfterTheOldOneKeptFailing() {
        AiGateway gateway = gateway(false, true);
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> gateway.ask(USER, "s", "u", false)).isInstanceOf(AiUnavailableException.class);
        }
        assertThat(gateway.states(USER)).containsEntry("groq", "OPEN");

        saved.put(USER, Map.of("groq", "a-new-groq-key"));
        fake.reply("groq", "hello");

        assertThat(gateway.ask(USER, "s", "u", false).text()).isEqualTo("hello");
    }

    @Test
    void reportsWhenEveryProviderFails() {
        assertThatThrownBy(() -> gateway(true, true).ask(USER, "s", "u", false))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessageContaining("could not answer");
        assertThat(fake.paths).hasSize(2);
        assertThat(List.copyOf(fake.paths)).allMatch(p -> p.endsWith("/chat/completions"));
    }
}
