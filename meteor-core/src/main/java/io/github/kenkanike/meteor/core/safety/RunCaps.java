package io.github.kenkanike.meteor.core.safety;

/**
 * Limits every run must stay within.
 *
 * @param maxUsers most virtual users at once
 * @param maxDurationSeconds longest run, ramp-up included
 * @param autoStopErrorPercent error rate that stops the run when held for {@code autoStopWindowSeconds}
 * @param autoStopWindowSeconds how long the error rate must stay above the limit before the run stops
 */
public record RunCaps(int maxUsers, int maxDurationSeconds, double autoStopErrorPercent, int autoStopWindowSeconds) {

    /** Limits for runs started from the hosted service. */
    public static final RunCaps HOSTED = new RunCaps(500, 30 * 60, 50.0, 30);

    public RunCaps {
        if (maxUsers < 1 || maxDurationSeconds < 1 || autoStopWindowSeconds < 1) {
            throw new IllegalArgumentException("caps must be positive");
        }
        if (autoStopErrorPercent <= 0 || autoStopErrorPercent > 100) {
            throw new IllegalArgumentException("auto-stop error rate must be above 0 and at most 100 percent");
        }
    }
}
