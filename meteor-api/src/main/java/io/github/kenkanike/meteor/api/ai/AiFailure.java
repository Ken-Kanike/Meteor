package io.github.kenkanike.meteor.api.ai;

import com.openai.errors.OpenAIServiceException;
import java.util.Locale;

/**
 * Why a provider did not answer, in terms a person can act on.
 *
 * <p>The provider's own message is read only to pick one of these. It is never shown or logged, because it can echo
 * request details.
 */
enum AiFailure {

    KEY_REFUSED("%s refused your key. Check that it is copied in full and still active"),
    LIMIT_REACHED("%s says your key has reached its limit. Wait a little, then try again"),
    MODEL_UNAVAILABLE("%s no longer offers the AI model Meteor asks for. Your key is not the problem"),
    NO_ANSWER("%s could not answer just now. Try again in a minute");

    private final String sentence;

    AiFailure(String sentence) {
        this.sentence = sentence;
    }

    /**
     * The failure as one sentence, without a full stop.
     *
     * @param providerName name such as groq
     * @return what to tell the person
     */
    String describe(String providerName) {
        String title = providerName.substring(0, 1).toUpperCase(Locale.ROOT) + providerName.substring(1);
        return sentence.formatted(title);
    }

    /**
     * Sorts an exception from a provider call.
     *
     * @param error what the call threw
     * @return the kind of failure
     */
    static AiFailure of(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof OpenAIServiceException service) {
                return of(service.statusCode(), String.valueOf(service.body()));
            }
        }
        return NO_ANSWER;
    }

    static AiFailure of(int status, String body) {
        String text = body.toLowerCase(Locale.ROOT);
        // Google answers 400, not 401, for a key it doesn't know.
        if (status == 401 || status == 403 || status == 400 && text.contains("api key")) {
            return KEY_REFUSED;
        }
        if (status == 429) {
            return LIMIT_REACHED;
        }
        // Groq answers 400 "model_decommissioned" for a retired model and 404 "model_not_found" for an unknown one.
        if (status == 404 || status == 410 || status == 400 && text.contains("model_")) {
            return MODEL_UNAVAILABLE;
        }
        return NO_ANSWER;
    }
}
