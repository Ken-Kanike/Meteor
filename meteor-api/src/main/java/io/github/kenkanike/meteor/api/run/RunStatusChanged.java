package io.github.kenkanike.meteor.api.run;

import java.util.UUID;

/**
 * Published when a run's status changes.
 *
 * @param runId the run
 * @param userId the run's owner
 * @param status new status
 * @param stopReason why it stopped, when it did
 */
public record RunStatusChanged(UUID runId, UUID userId, RunStatus status, String stopReason) {

    static RunStatusChanged of(Run run) {
        return new RunStatusChanged(run.getId(), run.getUserId(), run.getStatus(), run.getStopReason());
    }
}
