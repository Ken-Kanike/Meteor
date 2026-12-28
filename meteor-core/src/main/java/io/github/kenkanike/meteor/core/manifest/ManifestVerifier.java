package io.github.kenkanike.meteor.core.manifest;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;

/**
 * Checks a signed run manifest: algorithm, signature and expiry.
 */
public final class ManifestVerifier {

    private static final Base64.Decoder B64 = Base64.getUrlDecoder();

    private final PublicKey key;

    public ManifestVerifier(PublicKey key) {
        this.key = key;
    }

    /**
     * Verifies a manifest and returns its contents.
     *
     * @param jws compact JWS from the api
     * @param now current time
     * @return the manifest
     * @throws ManifestException when anything about it is wrong
     */
    public RunManifest verify(String jws, Instant now) {
        String[] parts = jws == null ? new String[0] : jws.split("\\.", -1);
        if (parts.length != 3) {
            throw new ManifestException("manifest is not a compact JWS");
        }
        try {
            Map<String, String> header = ManifestSigner.JSON.readValue(B64.decode(parts[0]),
                    new TypeReference<Map<String, String>>() { });
            if (!"EdDSA".equals(header.get("alg"))) {
                throw new ManifestException("manifest must be signed with EdDSA");
            }
            Signature signature = Signature.getInstance("Ed25519");
            signature.initVerify(key);
            signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!signature.verify(B64.decode(parts[2]))) {
                throw new ManifestException("manifest signature does not match");
            }
            RunManifest manifest = ManifestSigner.JSON.readValue(B64.decode(parts[1]), RunManifest.class);
            if (now.getEpochSecond() >= manifest.expiresAt()) {
                throw new ManifestException("manifest has expired");
            }
            return manifest;
        } catch (GeneralSecurityException | IllegalArgumentException | JacksonException e) {
            throw new ManifestException("manifest could not be read", e);
        }
    }
}
