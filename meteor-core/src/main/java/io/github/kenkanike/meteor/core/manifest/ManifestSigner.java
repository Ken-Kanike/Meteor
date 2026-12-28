package io.github.kenkanike.meteor.core.manifest;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/**
 * Signs run manifests as compact JWS tokens with Ed25519 ({@code alg: EdDSA}).
 */
public final class ManifestSigner {

    static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    private final PrivateKey key;
    private final String keyId;

    public ManifestSigner(PrivateKey key) {
        this.key = key;
        this.keyId = Ed25519Keys.keyId(Ed25519Keys.publicKeyOf(key));
    }

    /**
     * Signs a manifest.
     *
     * @param manifest the manifest
     * @return compact JWS: header.payload.signature
     */
    public String sign(RunManifest manifest) {
        Map<String, String> header = new LinkedHashMap<>();
        header.put("alg", "EdDSA");
        header.put("typ", "meteor-manifest+jwt");
        header.put("kid", keyId);
        String signingInput = B64.encodeToString(JSON.writeValueAsBytes(header)) + "."
                + B64.encodeToString(JSON.writeValueAsBytes(manifest));
        try {
            Signature signature = Signature.getInstance("Ed25519");
            signature.initSign(key);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + B64.encodeToString(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new ManifestException("could not sign the manifest", e);
        }
    }

    public String keyId() {
        return keyId;
    }
}
