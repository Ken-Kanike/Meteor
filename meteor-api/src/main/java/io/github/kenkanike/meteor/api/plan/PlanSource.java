package io.github.kenkanike.meteor.api.plan;

/** Where a stored plan came from. */
public enum PlanSource {
    /** Written or edited in the web app. */
    MANUAL,
    /** Drafted by AI from an OpenAPI spec. */
    AI,
    /** Uploaded as a JMeter .jmx file. */
    JMX
}
