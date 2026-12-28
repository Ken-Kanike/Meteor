package io.github.kenkanike.meteor.core.plan;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads and writes Meteor plans as JSON.
 *
 * <p>Unknown fields are rejected, so a typo or an invented field in AI output fails loudly instead of being ignored.
 * Missing numbers read as zero, and the plan rules then reject any that must be positive.
 */
public final class PlanJson {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    private PlanJson() {
    }

    /**
     * Parses and validates a plan.
     *
     * @param json plan JSON
     * @return the plan
     * @throws PlanValidationException when the JSON is malformed or breaks a plan rule
     */
    public static MeteorPlan read(String json) {
        if (json == null || json.isBlank()) {
            throw new PlanValidationException("plan JSON must not be empty");
        }
        try {
            return MAPPER.readValue(json, MeteorPlan.class);
        } catch (JacksonException e) {
            Throwable cause = e.getCause();
            if (cause instanceof PlanValidationException rule) {
                throw rule;
            }
            throw new PlanValidationException("plan JSON is not valid: " + e.getOriginalMessage());
        }
    }

    /**
     * Writes a plan as JSON.
     *
     * @param plan the plan
     * @return plan JSON
     */
    public static String write(MeteorPlan plan) {
        return MAPPER.writeValueAsString(plan);
    }
}
