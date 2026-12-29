package io.github.kenkanike.meteor.api.ai;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Supplies a person's own AI keys for the length of one call. */
public interface AiKeySource {

    /**
     * The keys a person has saved.
     *
     * @param userId the person
     * @return key by provider name; empty when they have saved none
     */
    Map<String, String> keysFor(UUID userId);

    /**
     * The provider the person wants tried before the others.
     *
     * @param userId the person
     * @return its short name, if they chose one
     */
    default Optional<String> firstChoice(UUID userId) {
        return Optional.empty();
    }
}
