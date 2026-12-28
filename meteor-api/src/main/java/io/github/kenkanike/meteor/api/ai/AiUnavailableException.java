package io.github.kenkanike.meteor.api.ai;

/** Thrown when no AI provider is set up, or every provider failed. */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }
}
