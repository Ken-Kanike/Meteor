package io.github.kenkanike.meteor.api.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI settings. Keys come only from the host's environment ({@code GEMINI_API_KEY}, {@code GROQ_API_KEY}); a
 * provider without a key is left out, and with no keys at all the AI features answer that they are off.
 *
 * @param gemini first choice
 * @param groq used when the first choice fails or is out of quota
 * @param timeout longest wait for one answer
 * @param dailyCallsPerUser AI calls each user may make per day
 */
@ConfigurationProperties("meteor.ai")
public record AiProperties(Provider gemini, Provider groq, Duration timeout, int dailyCallsPerUser) {

    public AiProperties {
        gemini = gemini == null ? new Provider(null, null, null) : gemini;
        groq = groq == null ? new Provider(null, null, null) : groq;
        timeout = timeout == null ? Duration.ofSeconds(30) : timeout;
        dailyCallsPerUser = dailyCallsPerUser <= 0 ? 20 : dailyCallsPerUser;
    }

    /**
     * One OpenAI-compatible provider.
     *
     * @param apiKey key from the host environment; blank turns the provider off
     * @param model model name
     * @param baseUrl the provider's OpenAI-compatible address
     */
    public record Provider(String apiKey, String model, String baseUrl) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank() && model != null && baseUrl != null;
        }
    }
}
