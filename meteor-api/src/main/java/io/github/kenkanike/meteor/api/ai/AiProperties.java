package io.github.kenkanike.meteor.api.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI settings. The server holds no AI keys: each person keeps their own Gemini or Groq key in their browser, and the
 * web app sends it with their AI requests.
 *
 * @param gemini first choice
 * @param groq used when the first choice fails or has no key
 * @param timeout longest wait for one answer
 * @param dailyCallsPerUser AI calls each user may make per day, a guard against runaway use of their own quota
 */
@ConfigurationProperties("meteor.ai")
public record AiProperties(Provider gemini, Provider groq, Duration timeout, int dailyCallsPerUser) {

    public AiProperties {
        gemini = gemini == null ? new Provider(null, null) : gemini;
        groq = groq == null ? new Provider(null, null) : groq;
        timeout = timeout == null ? Duration.ofSeconds(30) : timeout;
        dailyCallsPerUser = dailyCallsPerUser <= 0 ? 50 : dailyCallsPerUser;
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
