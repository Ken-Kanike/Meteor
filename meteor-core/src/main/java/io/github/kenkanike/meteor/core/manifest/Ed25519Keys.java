package io.github.kenkanike.meteor.core.manifest;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.EdECPrivateKey;
import java.security.spec.NamedParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Ed25519 key helpers using only the JDK.
 *
 * <p>Private keys are read from PKCS#8 PEM, as written by {@code openssl genpkey -algorithm ed25519}. Public keys are
 * published as JWK {@code x} values (the raw 32-byte key in URL-safe Base64).
 */
public final class Ed25519Keys {

    private static final int RAW_KEY_LENGTH = 32;

    private Ed25519Keys() {
    }

    public static KeyPair generate() {
        try {
            return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Ed25519 is not available", e);
        }
    }

    /**
     * Reads a PKCS#8 PEM private key.
     *
     * @param pem PEM text
     * @return the private key
     */
    public static PrivateKey privateKeyFromPem(String pem) {
        String base64 = pem.replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "").replaceAll("\\s", "");
        try {
            return KeyFactory.getInstance("Ed25519")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new ManifestException("not an Ed25519 private key in PKCS#8 PEM form", e);
        }
    }

    /**
     * Derives the public key that belongs to a private key.
     *
     * @param privateKey Ed25519 private key
     * @return the matching public key
     */
    public static PublicKey publicKeyOf(PrivateKey privateKey) {
        try {
            byte[] seed = ((EdECPrivateKey) privateKey).getBytes()
                    .orElseThrow(() -> new ManifestException("private key bytes are not available"));
            KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
            generator.initialize(NamedParameterSpec.ED25519, new FixedRandom(seed));
            return generator.generateKeyPair().getPublic();
        } catch (GeneralSecurityException e) {
            throw new ManifestException("could not derive the public key", e);
        }
    }

    /**
     * Encodes a public key as a JWK {@code x} value.
     *
     * @param publicKey Ed25519 public key
     * @return URL-safe Base64 of the raw 32-byte key
     */
    public static String toJwkX(PublicKey publicKey) {
        byte[] encoded = publicKey.getEncoded();
        byte[] raw = Arrays.copyOfRange(encoded, encoded.length - RAW_KEY_LENGTH, encoded.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    /**
     * Decodes a JWK {@code x} value into a public key.
     *
     * @param x URL-safe Base64 of the raw 32-byte key
     * @return the public key
     */
    public static PublicKey fromJwkX(String x) {
        try {
            byte[] raw = Base64.getUrlDecoder().decode(x);
            if (raw.length != RAW_KEY_LENGTH) {
                throw new ManifestException("an Ed25519 key is 32 bytes");
            }
            byte[] prefix = HexFormat.of().parseHex("302a300506032b6570032100");
            byte[] encoded = new byte[prefix.length + raw.length];
            System.arraycopy(prefix, 0, encoded, 0, prefix.length);
            System.arraycopy(raw, 0, encoded, prefix.length, raw.length);
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new ManifestException("not a valid Ed25519 public key", e);
        }
    }

    /**
     * A short key id: the first 16 hex characters of the SHA-256 of the JWK {@code x} value.
     *
     * @param publicKey Ed25519 public key
     * @return key id
     */
    public static String keyId(PublicKey publicKey) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(toJwkX(publicKey).getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Feeds a fixed seed to the key generator, so a private key's public half can be rebuilt. */
    private static final class FixedRandom extends java.security.SecureRandom {
        private final byte[] seed;

        FixedRandom(byte[] seed) {
            this.seed = seed.clone();
        }

        @Override
        public void nextBytes(byte[] bytes) {
            System.arraycopy(seed, 0, bytes, 0, Math.min(seed.length, bytes.length));
        }
    }
}
