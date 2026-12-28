package io.github.kenkanike.meteor.api.runner;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Makes and hashes runner pairing tokens.
 *
 * <p>A token is {@code mtr_} followed by 32 random bytes in URL-safe Base64. Only its SHA-256 hash is stored, so a
 * database leak doesn't expose working tokens.
 */
public final class RunnerTokens {

    /** Prefix that makes Meteor runner tokens easy to spot in secret scanners. */
    public static final String PREFIX = "mtr_";

    private static final SecureRandom RANDOM = new SecureRandom();

    private RunnerTokens() {
    }

    public static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    public static boolean looksValid(String token) {
        return token != null && token.startsWith(PREFIX) && token.length() == PREFIX.length() + 43;
    }
}
