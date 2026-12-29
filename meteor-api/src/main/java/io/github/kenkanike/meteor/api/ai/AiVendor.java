package io.github.kenkanike.meteor.api.ai;

import java.util.Arrays;
import java.util.Optional;

/**
 * The AI companies a person can bring a key from, in the order Meteor tries them: those with a free tier first, so a
 * paid key is spent only when it is the only one or the person asks for it first.
 */
public enum AiVendor {

    GEMINI("gemini", "Gemini", "X-Meteor-Gemini-Key", true),
    GROQ("groq", "Groq", "X-Meteor-Groq-Key", true),
    OPENROUTER("openrouter", "OpenRouter", "X-Meteor-OpenRouter-Key", true),
    MISTRAL("mistral", "Mistral", "X-Meteor-Mistral-Key", true),
    OPENAI("openai", "OpenAI", "X-Meteor-OpenAI-Key", true),
    /** Anthropic's OpenAI-compatible address refuses the JSON-object setting, so the prompt alone asks for JSON. */
    ANTHROPIC("anthropic", "Claude", "X-Meteor-Anthropic-Key", false),
    DEEPSEEK("deepseek", "DeepSeek", "X-Meteor-DeepSeek-Key", true);

    /** Names the provider to try before the others. It holds no secret. */
    public static final String FIRST_HEADER = "X-Meteor-AI-First";

    private final String id;
    private final String title;
    private final String header;
    private final boolean jsonMode;

    AiVendor(String id, String title, String header, boolean jsonMode) {
        this.id = id;
        this.title = title;
        this.header = header;
        this.jsonMode = jsonMode;
    }

    /**
     * The short name used in settings, the api and stored reports.
     *
     * @return name such as groq
     */
    public String id() {
        return id;
    }

    /**
     * The name people know.
     *
     * @return name such as Groq
     */
    public String title() {
        return title;
    }

    /**
     * The request header that carries this provider's key.
     *
     * @return header name
     */
    public String header() {
        return header;
    }

    /**
     * Whether a request may ask for a JSON object through the response format.
     *
     * @return true when the provider accepts it
     */
    public boolean jsonMode() {
        return jsonMode;
    }

    /**
     * Finds a provider by its short name.
     *
     * @param id name such as groq
     * @return the provider, if Meteor knows it
     */
    public static Optional<AiVendor> of(String id) {
        return Arrays.stream(values()).filter(v -> v.id.equals(id)).findFirst();
    }
}
