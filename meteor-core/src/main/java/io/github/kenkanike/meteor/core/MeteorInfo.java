package io.github.kenkanike.meteor.core;

/**
 * Basic facts about this Meteor build, shared by the api and the runner.
 */
public final class MeteorInfo {

    /** Product name shown in logs and in the User-Agent of every load request. */
    public static final String NAME = "Meteor";

    private MeteorInfo() {
    }

    /**
     * Builds the User-Agent sent with every load request, so a site owner can identify Meteor traffic.
     *
     * @param version the running Meteor version
     * @param runId the id of the run that sends the request
     * @return a User-Agent value such as {@code Meteor/0.1.0 (run 42)}
     */
    public static String userAgent(String version, String runId) {
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("version must not be blank");
        }
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("runId must not be blank");
        }
        return NAME + "/" + version + " (run " + runId + ")";
    }
}
