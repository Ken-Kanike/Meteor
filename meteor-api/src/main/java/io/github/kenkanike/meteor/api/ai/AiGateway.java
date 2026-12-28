package io.github.kenkanike.meteor.api.ai;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Service;

/**
 * Sends prompts to the first provider that answers. Gemini is tried first and Groq takes over when it fails, so a
 * free-tier quota running out doesn't stop the feature.
 */
@Service
public class AiGateway {

    private static final Logger LOG = LoggerFactory.getLogger(AiGateway.class);

    private final List<AiProvider> providers;

    public AiGateway(List<AiProvider> providers) {
        this.providers = providers;
    }

    public boolean available() {
        return !providers.isEmpty();
    }

    /**
     * Asks for an answer.
     *
     * @param system instructions
     * @param user the request, already redacted
     * @param json whether the answer must be a JSON object
     * @return the answer and which model wrote it
     * @throws AiUnavailableException when no provider is set up or all failed
     */
    public AiAnswer ask(String system, String user, boolean json) {
        if (providers.isEmpty()) {
            throw new AiUnavailableException("AI features are off on this server");
        }
        RuntimeException last = null;
        for (AiProvider provider : providers) {
            try {
                Prompt prompt = new Prompt(List.of(new SystemMessage(system), new UserMessage(user)),
                        options(provider.model(), json));
                ChatResponse response = provider.chat().call(prompt);
                String text = response.getResult() == null ? null : response.getResult().getOutput().getText();
                if (text == null || text.isBlank()) {
                    throw new IllegalStateException("empty answer");
                }
                return new AiAnswer(text.strip(), provider.name(), provider.model());
            } catch (RuntimeException e) {
                LOG.warn("AI provider {} failed: {}", provider.name(), e.getClass().getSimpleName());
                last = e;
            }
        }
        throw new AiUnavailableException("the AI providers could not answer just now");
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
