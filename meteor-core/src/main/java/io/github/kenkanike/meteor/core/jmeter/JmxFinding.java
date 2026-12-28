package io.github.kenkanike.meteor.core.jmeter;

/**
 * Something in a {@code .jmx} file that Meteor won't run without the user's say-so.
 *
 * @param kind what was found
 * @param element the element's name or class, so the user can find it in JMeter
 * @param detail a plain-language explanation
 */
public record JmxFinding(Kind kind, String element, String detail) {

    /** Kinds of findings. */
    public enum Kind {
        /** An element that runs code, such as a JSR223, BeanShell or OS Process sampler. */
        SCRIPT_ELEMENT,
        /** A JMeter function that runs code, such as {@code __groovy}. */
        SCRIPT_FUNCTION,
        /** A request host built from variables, which can't be checked for ownership. */
        DYNAMIC_HOST
    }
}
