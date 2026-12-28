package io.github.kenkanike.meteor.api.target;

import java.util.List;

/**
 * Reads the challenge values a host publishes for one verification method.
 */
public interface ChallengeSource {

    /**
     * Which method this source handles.
     *
     * @return the method
     */
    VerificationMethod method();

    /**
     * Reads the published values.
     *
     * @param host verified host name
     * @return values found, empty when none could be read
     */
    List<String> read(String host);
}
