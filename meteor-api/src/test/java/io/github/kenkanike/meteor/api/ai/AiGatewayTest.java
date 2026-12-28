package io.github.kenkanike.meteor.api.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AiGatewayTest {

    private FakeAiServer fake;

    @BeforeEach
    void start() throws Exception {
        fake = new FakeAiServer();
    }

    @AfterEach
    void stop() {
        fake.close();
    }

    private AiGateway gateway(boolean gemini, boolean groq) {
        AiProperties properties = new AiProperties(
                new AiProperties.Provider(gemini ? "test-key" : "", "gemini-test", fake.baseUrl("gemini")),
                new AiProperties.Provider(groq ? "test-key" : "", "groq-test", fake.baseUrl("groq")),
                Duration.ofSeconds(5), 20);
        return new AiGateway(new AiConfig().aiProviders(properties));
    }

    @Test
    void usesGeminiFirst() {
        fake.reply("gemini", "{\"ok\":true}");

        AiGateway.AiAnswer answer = gateway(true, true).ask("system", "user", true);

        assertThat(answer.text()).isEqualTo("{\"ok\":true}");
        assertThat(answer.provider()).isEqualTo("gemini");
        assertThat(fake.paths).containsExactly("/gemini/v1/chat/completions");
        assertThat(fake.prompts.get(0)).contains("json_object").contains("gemini-test");
    }

    @Test
    void fallsBackToGroqWhenGeminiFails() {
        fake.reply("groq", "hello");

        AiGateway.AiAnswer answer = gateway(true, true).ask("system", "user", false);

        assertThat(answer.provider()).isEqualTo("groq");
        assertThat(answer.model()).isEqualTo("groq-test");
    }

    @Test
    void leavesOutProvidersWithoutKeysAndSaysWhenAiIsOff() {
        assertThat(gateway(false, true).available()).isTrue();
        AiGateway off = gateway(false, false);

        assertThat(off.available()).isFalse();
        assertThatThrownBy(() -> off.ask("s", "u", false)).isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void skipsAProviderWhoseCircuitIsOpen() {
        AiGateway gateway = gateway(true, true);
        for (int i = 0; i < 3; i++) {
            fake.reply("groq", "ok");
            gateway.ask("s", "u", false);
        }
        int geminiCalls = (int) fake.paths.stream().filter(p -> p.startsWith("/gemini")).count();
        fake.reply("groq", "ok");

        gateway.ask("s", "u", false);

        assertThat(gateway.states()).containsEntry("gemini", "OPEN");
        assertThat(fake.paths.stream().filter(p -> p.startsWith("/gemini")).count()).isEqualTo(geminiCalls);
    }

    @Test
    void reportsWhenEveryProviderFails() {
        assertThatThrownBy(() -> gateway(true, true).ask("s", "u", false))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessageContaining("could not answer");
        assertThat(fake.paths).hasSize(2);
        assertThat(List.copyOf(fake.paths)).allMatch(p -> p.endsWith("/chat/completions"));
    }
}
