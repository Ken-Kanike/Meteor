package io.github.kenkanike.meteor.core.plan;

/**
 * Thrown when a Meteor plan breaks one of the plan rules.
 */
public class PlanValidationException extends RuntimeException {

    public PlanValidationException(String message) {
        super(message);
    }
}
