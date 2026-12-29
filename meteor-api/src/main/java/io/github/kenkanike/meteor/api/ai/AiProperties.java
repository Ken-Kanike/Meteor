package io.github.kenkanike.meteor.api.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI settings. The server holds no AI keys: each person keeps their own provider keys in their browser, and the
 * web app sends it with their AI requests.
 *
 * @param gemini Google Gemini
 * @param groq Groq
 * @param mistral Mistral
 * @param openrouter OpenRouter, one key for many models
 * @param openai OpenAI
 * @param anthropic Anthropic's Claude
 * @param deepseek DeepSeek
 * @param timeout longest wait for one answer
 * @param dailyCallsPerUser AI calls each user may make per day, a guard against runaway use of their own quota
 */
@ConfigurationProperties("meteor.ai")
public record AiProperties(Provider gemini, Provider groq, Provider mistral, Provider openrouter, Provider openai,
                           Provider anthropic, Provider deepseek, Duration timeout, int dailyCallsPerUser) {

    public AiProperties {
        timeout = timeout == null ? Duration.ofSeconds(30) : timeout;
        dailyCallsPerUser = dailyCallsPerUser <= 0 ? 50 : dailyCallsPerUser;
    }

    /**
     * Settings with only the first two providers, or none.
     *
     * @param gemini Google Gemini, or null
     * @param groq Groq, or null
     * @param timeout longest wait for one answer
     * @param dailyCallsPerUser AI calls each user may make per day
     * @return the settings
     */
    static AiProperties of(Provider gemini, Provider groq, Duration timeout, int dailyCallsPerUser) {
        return new AiProperties(gemini, groq, null, null, null, null, null, timeout, dailyCallsPerUser);
    }

    /**
     * One provider's settings.
     *
     * @param vendor which provider
     * @return its settings, or null when it has none
     */
    Provider provider(AiVendor vendor) {
        return switch (vendor) {
            case GEMINI -> gemini;
            case GROQ -> groq;
            case MISTRAL -> mistral;
            case OPENROUTER -> openrouter;
            case OPENAI -> openai;
            case ANTHROPIC -> anthropic;
            case DEEPSEEK -> deepseek;
        };
    }

    /**
     * One OpenAI-compatible provider.
     *
     * @param model model name
     * @param baseUrl the provider's OpenAI-compatible address
     */
    public record Provider(String model, String baseUrl) {

        public boolean configured() {
            return model != null && !model.isBlank() && baseUrl != null && !baseUrl.isBlank();
        }
    }
}
