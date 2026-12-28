package io.github.kenkanike.meteor.core.plan;

/**
 * How many virtual users run, and for how long.
 *
 * @param users peak number of virtual users
 * @param rampUpSeconds time taken to go from zero to {@code users}
 * @param holdSeconds time spent at peak after the ramp-up
 */
public record LoadProfile(int users, int rampUpSeconds, int holdSeconds) {

    public LoadProfile {
        if (users < 1) {
            throw new PlanValidationException("load needs at least one user");
        }
        if (rampUpSeconds < 0) {
            throw new PlanValidationException("ramp-up must not be negative");
        }
        if (holdSeconds < 1) {
            throw new PlanValidationException("hold time must be at least one second");
        }
    }

    /**
     * Total run length, ramp-up included.
     *
     * @return seconds from start to finish
     */
    public int totalSeconds() {
        return rampUpSeconds + holdSeconds;
    }
}
