package io.github.kenkanike.meteor.api.ai;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Reads a person's own AI keys from the request they came with. The keys live only in the person's browser, encrypted
 * under their passphrase; the web app sends them in {@code X-Meteor-Gemini-Key} and {@code X-Meteor-Groq-Key} on AI
 * requests only. The api uses them for that request and never stores, logs or returns them.
 */
@Component
public class RequestAiKeys implements AiKeySource {

    /** Header name for each provider's key. */
    public static final Map<String, String> HEADERS = Map.of(
            "gemini", "X-Meteor-Gemini-Key",
            "groq", "X-Meteor-Groq-Key");

    /** Provider keys are long runs of letters, digits and a few separators. */
    private static final Pattern KEY_SHAPE = Pattern.compile("[A-Za-z0-9_\\-.]{20,200}");

    @Override
    public Map<String, String> keysFor(UUID userId) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return Map.of();
        }
        return read(attributes.getRequest());
    }

    /**
     * The well-formed keys on a request.
     *
     * @param request the incoming request
     * @return key by provider name, in the order providers are tried
     * @throws IllegalArgumentException when a key header is present but doesn't look like a key
     */
    public static Map<String, String> read(HttpServletRequest request) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String provider : new String[] {"gemini", "groq"}) {
            String value = request.getHeader(HEADERS.get(provider));
            if (value == null || value.isBlank()) {
                continue;
            }
            String key = value.strip();
            if (!KEY_SHAPE.matcher(key).matches()) {
                throw new IllegalArgumentException("the " + provider + " key sent with this request doesn't look like an "
                        + "API key; save it again in Settings");
            }
            out.put(provider, key);
        }
        return out;
    }
}
