package io.github.kenkanike.meteor.api.ai;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Sends prompts with the caller's own keys to the first provider that answers. Gemini is tried first and Groq takes
 * over when it fails or has no key, so a free-tier quota running out doesn't stop the feature.
 *
 * <p>Keys are read for each call and never logged; a failure is logged by its exception type only, because provider
 * error messages can echo request details.
 */
@Service
public class AiGateway {

    private static final Logger LOG = LoggerFactory.getLogger(AiGateway.class);

    /** After half of the last six calls fail, a provider is skipped for that person's key for two minutes. */
    static final CircuitBreakerConfig BREAKER = CircuitBreakerConfig.custom()
            .slidingWindowSize(6)
            .minimumNumberOfCalls(3)
            .failureRateThreshold(50)
            .waitDurationInOpenState(Duration.ofMinutes(2))
            .permittedNumberOfCallsInHalfOpenState(1)
            .build();

    private final List<AiProvider> providers;
    private final AiKeySource keys;
    private final Duration timeout;
    private final MeterRegistry meters;
    private final Cache<String, CircuitBreaker> breakers = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(1)).maximumSize(50_000).build();

    public AiGateway(List<AiProvider> providers, AiKeySource keys, Duration timeout) {
        this(providers, keys, new AiProperties(null, null, timeout, 0), new SimpleMeterRegistry());
    }

    @Autowired
    public AiGateway(List<AiProvider> providers, AiKeySource keys, AiProperties properties, MeterRegistry meters) {
        this.providers = providers;
        this.keys = keys;
        this.timeout = properties.timeout();
        this.meters = meters;
    }

    /**
     * The providers this server can call, by name.
     *
     * @return provider names in the order they are tried
     */
    public List<String> providerNames() {
        return providers.stream().map(AiProvider::name).toList();
    }

    /**
     * Each provider's state for one person: {@code NO_KEY} when they saved no key for it, otherwise its circuit
     * state, such as CLOSED or OPEN.
     *
     * @param userId the person
     * @return state by provider name
     */
    public Map<String, String> states(UUID userId) {
        Map<String, String> saved = keys.keysFor(userId);
        Map<String, String> out = new LinkedHashMap<>();
        for (AiProvider provider : providers) {
            out.put(provider.name(), saved.containsKey(provider.name())
                    ? breaker(userId, provider, saved.get(provider.name())).getState().name() : "NO_KEY");
        }
        return out;
    }

    /**
     * Whether the person can use AI features: at least one provider has their key.
     *
     * @param userId the person
     * @return true when an AI request could be sent
     */
    public boolean available(UUID userId) {
        Map<String, String> saved = keys.keysFor(userId);
        return providers.stream().anyMatch(p -> saved.containsKey(p.name()));
    }

    /**
     * Asks for an answer using the person's keys.
     *
     * @param userId whose keys to use
     * @param system instructions
     * @param user the request, already redacted
     * @param json whether the answer must be a JSON object
     * @return the answer and which model wrote it
     * @throws AiUnavailableException when the person saved no key, or every provider failed
     */
    public AiAnswer ask(UUID userId, String system, String user, boolean json) {
        Map<String, String> saved = keys.keysFor(userId);
        List<String> reasons = new ArrayList<>();
        for (AiProvider provider : providers) {
            String key = saved.get(provider.name());
            if (key == null) {
                continue;
            }
            CircuitBreaker breaker = breaker(userId, provider, key);
            try {
                AiAnswer answer = breaker.executeSupplier(() -> call(provider, key, system, user, json));
                count(provider, "success");
                return answer;
            } catch (CallNotPermittedException e) {
                count(provider, "skipped");
                LOG.info("Skipping AI provider {} while its circuit is open", provider.name());
                reasons.add(AiFailure.NO_ANSWER.describe(provider.name()));
            } catch (RuntimeException e) {
                count(provider, "failure");
                AiFailure failure = AiFailure.of(e);
                LOG.warn("AI provider {} failed: {} ({})", provider.name(), failure, e.getClass().getSimpleName());
                reasons.add(failure.describe(provider.name()));
            }
        }
        if (reasons.isEmpty()) {
            throw new AiUnavailableException("add your own Gemini or Groq API key in Settings, or unlock it there, "
                    + "to use AI features");
        }
        throw new AiUnavailableException(String.join(". ", reasons) + ".");
    }

    /**
     * Sends one tiny request with a key, to tell the person whether it works before they rely on it.
     *
     * @param providerName gemini or groq
     * @param key the key to try
     * @return empty when the key works, otherwise a short reason
     */
    public Optional<String> check(String providerName, String key) {
        AiProvider provider = providers.stream().filter(p -> p.name().equals(providerName)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown provider"));
        try {
            call(provider, key, "Answer with the single word OK.", "Are you there?", false);
            return Optional.empty();
        } catch (RuntimeException e) {
            AiFailure failure = AiFailure.of(e);
            LOG.info("Key check for {} failed: {} ({})", providerName, failure, e.getClass().getSimpleName());
            return Optional.of(failure.describe(providerName) + ".");
        }
    }

    /** Each key has its own breaker, so replacing a bad key works at once. Only a short hash of the key is held. */
    private CircuitBreaker breaker(UUID userId, AiProvider provider, String key) {
        return breakers.get(userId + "/" + provider.name() + "/" + key.hashCode(), k -> CircuitBreaker.of("ai-" + provider.name(), BREAKER));
    }

    private void count(AiProvider provider, String outcome) {
        meters.counter("meteor.ai.calls", "provider", provider.name(), "outcome", outcome).increment();
    }

    private AiAnswer call(AiProvider provider, String key, String system, String user, boolean json) {
        Prompt prompt = new Prompt(List.of(new SystemMessage(system), new UserMessage(user)),
                options(provider.model(), json));
        ChatResponse response = chat(provider, key).call(prompt);
        String text = response.getResult() == null ? null : response.getResult().getOutput().getText();
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("empty answer");
        }
        return new AiAnswer(text.strip(), provider.name(), provider.model());
    }

    private ChatModel chat(AiProvider provider, String key) {
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(provider.baseUrl())
                .apiKey(key)
                .model(provider.model())
                .temperature(0.2)
                .timeout(timeout)
                .maxRetries(0)
                .build();
        return OpenAiChatModel.builder().options(options).build();
    }

    /** Per-call options replace the defaults, so the model and temperature are set again here. */
    private static OpenAiChatOptions options(String model, boolean json) {
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder().model(model).temperature(0.2);
        if (json) {
            OpenAiChatModel.ResponseFormat format = new OpenAiChatModel.ResponseFormat();
            format.setType(OpenAiChatModel.ResponseFormat.Type.JSON_OBJECT);
            builder.responseFormat(format);
        }
        return builder.build();
    }

    /**
     * An answer.
     *
     * @param text what the model wrote
     * @param provider which provider answered
     * @param model which model answered
     */
    public record AiAnswer(String text, String provider, String model) {
    }
}
