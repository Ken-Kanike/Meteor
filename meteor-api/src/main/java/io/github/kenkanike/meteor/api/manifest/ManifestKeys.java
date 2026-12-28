package io.github.kenkanike.meteor.api.manifest;

import io.github.kenkanike.meteor.core.manifest.Ed25519Keys;
import io.github.kenkanike.meteor.core.manifest.ManifestSigner;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The Ed25519 key that signs run manifests.
 *
 * <p>In production the key is read from a secret file named by {@code MANIFEST_SIGNING_KEY_PATH}. Without one, a key
 * is generated for this process only, which is fine for local development but means runners must refetch the public
 * key after every restart.
 */
@Component
public class ManifestKeys {

    private static final Logger log = LoggerFactory.getLogger(ManifestKeys.class);

    private final PublicKey publicKey;
    private final ManifestSigner signer;

    public ManifestKeys(@Value("${meteor.manifest.signing-key-path:}") String keyPath) {
        PrivateKey privateKey;
        if (keyPath == null || keyPath.isBlank()) {
            log.warn("No manifest signing key configured; generating a temporary one for this process");
            KeyPair pair = Ed25519Keys.generate();
            privateKey = pair.getPrivate();
            publicKey = pair.getPublic();
        } else {
            try {
                privateKey = Ed25519Keys.privateKeyFromPem(Files.readString(Path.of(keyPath), StandardCharsets.US_ASCII));
            } catch (IOException e) {
                throw new UncheckedIOException("could not read the manifest signing key", e);
            }
            publicKey = Ed25519Keys.publicKeyOf(privateKey);
        }
        signer = new ManifestSigner(privateKey);
    }

    public ManifestSigner signer() {
        return signer;
    }

    public PublicKey publicKey() {
        return publicKey;
    }
}
