package io.github.kenkanike.meteor.api.run;

/** Where a run stands. */
public enum RunStatus {
    /** Waiting for a runner to pick it up. */
    QUEUED,
    /** A runner has taken it and is preparing. */
    CLAIMED,
    /** Load is being sent. */
    RUNNING,
    /** A stop was asked for and the runner hasn't confirmed yet. */
    STOPPING,
    /** Finished, on schedule or after a stop. */
    DONE,
    /** The runner could not run it. */
    FAILED,
    /** Stopped before any runner picked it up. */
    CANCELLED;

    /**
     * Whether the run still holds the user's single active slot.
     *
     * @return true while queued, claimed, running or stopping
     */
    public boolean isActive() {
        return this == QUEUED || this == CLAIMED || this == RUNNING || this == STOPPING;
    }
}
