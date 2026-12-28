package io.github.kenkanike.meteor.api.manifest;

import io.github.kenkanike.meteor.core.manifest.Ed25519Keys;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Publishes the public key runners use to check run manifests, as a JSON Web Key Set.
 */
@RestController
public class WellKnownKeysController {

    private final ManifestKeys keys;

    public WellKnownKeysController(ManifestKeys keys) {
        this.keys = keys;
    }

    @GetMapping("/.well-known/meteor-keys")
    public KeySet keys() {
        return new KeySet(List.of(new Jwk("OKP", "Ed25519", Ed25519Keys.toJwkX(keys.publicKey()),
                keys.signer().keyId(), "sig", "EdDSA")));
    }

    public record KeySet(List<Jwk> keys) {
    }

    public record Jwk(String kty, String crv, String x, String kid, String use, String alg) {
    }
}
