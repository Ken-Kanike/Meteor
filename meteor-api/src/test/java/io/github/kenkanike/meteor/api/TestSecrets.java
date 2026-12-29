package io.github.kenkanike.meteor.api;

import java.security.SecureRandom;
import java.util.Base64;

/** Throwaway secrets for tests, made fresh on each run so none is ever committed. */
public final class TestSecrets {

    /** A stand-in AI key; the fake AI server accepts anything. */
    public static final String API_KEY = "fake-provider-key-for-tests";

    private TestSecrets() {
    }

    /** A random 256-bit key in the form METEOR_SECRETS_KEY takes. */
    public static String randomKey() {
        byte[] raw = new byte[32];
        new SecureRandom().nextBytes(raw);
        return Base64.getEncoder().encodeToString(raw);
    }
}
