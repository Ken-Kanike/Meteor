package io.github.kenkanike.meteor.core.plan;

import java.util.List;

/**
 * A user journey: steps that one virtual user runs in order.
 *
 * @param name scenario name
 * @param weight share of virtual users that run this scenario, relative to the other scenarios
 * @param steps the requests, in order
 */
public record Scenario(String name, int weight, List<Step> steps) {

    public Scenario {
        if (name == null || name.isBlank()) {
            throw new PlanValidationException("scenario name must not be blank");
        }
        if (weight < 1 || weight > 100) {
            throw new PlanValidationException("scenario '" + name + "' weight must be between 1 and 100");
        }
        if (steps == null || steps.isEmpty()) {
            throw new PlanValidationException("scenario '" + name + "' needs at least one step");
        }
        steps = List.copyOf(steps);
    }
}
