package io.github.kenkanike.meteor.core.jmeter;

/**
 * Thrown when a {@code .jmx} file can't be read safely.
 */
public class JmxRejectedException extends RuntimeException {

    public JmxRejectedException(String message) {
        super(message);
    }

    public JmxRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
