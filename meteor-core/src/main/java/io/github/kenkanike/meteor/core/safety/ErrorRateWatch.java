package io.github.kenkanike.meteor.core.safety;

/**
 * Decides when a run must stop because too many requests are failing.
 *
 * <p>Feed it one second of results at a time. It trips once the error rate stays above the limit for the whole
 * window, so a short spike doesn't end a run but a site that is clearly struggling isn't hammered.
 */
public final class ErrorRateWatch {

    private final RunCaps caps;
    private int secondsAboveLimit;

    public ErrorRateWatch(RunCaps caps) {
        this.caps = caps;
    }

    /**
     * Records one second of results.
     *
     * @param samples requests finished in that second
     * @param errors failed requests in that second
     * @return true when the run must stop
     */
    public boolean record(long samples, long errors) {
        if (samples < 0 || errors < 0 || errors > samples) {
            throw new IllegalArgumentException("errors must be between 0 and samples");
        }
        if (samples == 0) {
            return tripped();
        }
        double percent = errors * 100.0 / samples;
        secondsAboveLimit = percent > caps.autoStopErrorPercent() ? secondsAboveLimit + 1 : 0;
        return tripped();
    }

    /**
     * Whether the limit has been held for the whole window.
     *
     * @return true when the run must stop
     */
    public boolean tripped() {
        return secondsAboveLimit >= caps.autoStopWindowSeconds();
    }
}
