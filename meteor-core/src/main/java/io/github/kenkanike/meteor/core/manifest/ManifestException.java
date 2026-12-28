package io.github.kenkanike.meteor.core.manifest;

/**
 * Thrown when a run manifest can't be trusted: bad signature, wrong algorithm, expired or malformed.
 */
public class ManifestException extends RuntimeException {

    public ManifestException(String message) {
        super(message);
    }

    public ManifestException(String message, Throwable cause) {
        super(message, cause);
    }
}
