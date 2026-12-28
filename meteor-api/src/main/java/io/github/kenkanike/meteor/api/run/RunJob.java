package io.github.kenkanike.meteor.api.run;

import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.util.Set;
import java.util.UUID;

/**
 * What a runner receives for a claimed run.
 *
 * @param runId the run
 * @param kind whether the test is a Meteor plan or a {@code .jmx} file
 * @param content plan JSON or {@code .jmx} XML
 * @param hosts hosts the runner may send requests to
 * @param caps limits the runner must enforce
 * @param manifest the signed manifest covering the hosts, caps and content; the runner trusts only this
 */
public record RunJob(UUID runId, Kind kind, String content, Set<String> hosts, RunCaps caps, String manifest) {

    /** Test formats a job can carry. */
    public enum Kind {
        PLAN,
        JMX
    }
}
