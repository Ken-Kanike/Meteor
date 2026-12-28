package io.github.kenkanike.meteor.core.safety;

/**
 * A reason a plan may not run as written.
 *
 * @param kind what rule was broken
 * @param detail plain-language explanation
 */
public record Violation(Kind kind, String detail) {

    /** Rules a plan can break. */
    public enum Kind {
        /** A request goes to a host the user hasn't verified. */
        UNVERIFIED_HOST,
        /** More virtual users than the caps allow. */
        TOO_MANY_USERS,
        /** The run is longer than the caps allow. */
        TOO_LONG
    }
}
