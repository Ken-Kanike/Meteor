package io.github.kenkanike.meteor.api.settings;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Encrypts small secrets, such as a person's AI keys, with AES-256-GCM before they reach the database.
 *
 * <p>The 256-bit key comes from {@code METEOR_SECRETS_KEY} in the host's environment, so a copy of the database alone
 * reveals nothing. Each value gets a fresh 96-bit nonce, and the caller's context (such as the user id and provider)
 * is bound in as associated data, so a stored value can't be moved to another row and still decrypt. Stored form:
 * one version byte, the nonce, then the ciphertext with its 128-bit tag.
 */
@Component
public class SecretCipher {

    private static final Logger LOG = LoggerFactory.getLogger(SecretCipher.class);
    private static final byte VERSION = 1;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public SecretCipher(@Value("${meteor.secrets.key:}") String base64Key) {
        this.key = parse(base64Key);
        if (key == null) {
            LOG.warn("METEOR_SECRETS_KEY is not set, so people can't save AI keys");
        }
    }

    /** Whether a key is set up. */
    public boolean configured() {
        return key != null;
    }

    /**
     * Encrypts a value.
     *
     * @param plain the secret
     * @param context what the value belongs to; the same context is needed to decrypt it
     * @return the stored form
     */
    public byte[] encrypt(String plain, String context) {
        requireKey();
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(1 + NONCE_BYTES + sealed.length).put(VERSION).put(nonce).put(sealed).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("could not encrypt", e);
        }
    }

    /**
     * Decrypts a value.
     *
     * @param stored the stored form
     * @param context the context it was encrypted with
     * @return the secret
     * @throws IllegalStateException when the value was changed, belongs elsewhere or the key is wrong
     */
    public String decrypt(byte[] stored, String context) {
        requireKey();
        if (stored.length < 1 + NONCE_BYTES + TAG_BITS / 8 || stored[0] != VERSION) {
            throw new IllegalStateException("unknown secret format");
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key,
                    new GCMParameterSpec(TAG_BITS, Arrays.copyOfRange(stored, 1, 1 + NONCE_BYTES)));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(stored, 1 + NONCE_BYTES, stored.length - 1 - NONCE_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("could not decrypt", e);
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new SecretsNotConfiguredException();
        }
    }

    private static SecretKeySpec parse(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            return null;
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64Key.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("METEOR_SECRETS_KEY must be base64");
        }
        if (raw.length != 32) {
            throw new IllegalStateException("METEOR_SECRETS_KEY must be 32 bytes, base64-encoded");
        }
        return new SecretKeySpec(raw, "AES");
    }

    /** Thrown when a secret must be stored or read but no key is set up. */
    public static class SecretsNotConfiguredException extends RuntimeException {
        public SecretsNotConfiguredException() {
            super("this server can't store keys yet; its METEOR_SECRETS_KEY setting is missing");
        }
    }
}
