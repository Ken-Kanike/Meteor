package io.github.kenkanike.meteor.api.ai;

/** Thrown when today's AI allowance is used up. */
public class AiLimitException extends RuntimeException {

    public AiLimitException(String message) {
        super(message);
    }
}
