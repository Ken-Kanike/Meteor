package io.github.kenkanike.meteor.core.manifest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.security.KeyPair;
import java.security.PublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ManifestSigningTest {

    private final KeyPair keys = Ed25519Keys.generate();
    private final ManifestSigner signer = new ManifestSigner(keys.getPrivate());
    private final ManifestVerifier verifier = new ManifestVerifier(keys.getPublic());
    private final Instant now = Instant.ofEpochSecond(1_800_000_000L);

    private RunManifest manifest() {
        return new RunManifest("run-1", "user-1", Set.of("shop.example.com"), RunCaps.HOSTED,
                ContentHash.of("{}"), now.getEpochSecond(), now.getEpochSecond() + 3600);
    }

    @Test
    void signedManifestVerifiesAndRoundTrips() {
        String jws = signer.sign(manifest());

        assertThat(jws.split("\\.")).hasSize(3);
        assertThat(verifier.verify(jws, now.plusSeconds(10))).isEqualTo(manifest());
    }

    @Test
    void rejectsExpiredManifests() {
        String jws = signer.sign(manifest());

        assertThatThrownBy(() -> verifier.verify(jws, now.plusSeconds(3600)))
                .isInstanceOf(ManifestException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void rejectsTamperedPayloadsAndOtherKeys() {
        String jws = signer.sign(manifest());
        String[] parts = jws.split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                new String(Base64.getUrlDecoder().decode(parts[1])).replace("shop.example.com", "victim.example.org")
                        .getBytes());

        assertThatThrownBy(() -> verifier.verify(parts[0] + "." + forgedPayload + "." + parts[2], now))
                .isInstanceOf(ManifestException.class);
        assertThatThrownBy(() -> new ManifestVerifier(Ed25519Keys.generate().getPublic()).verify(jws, now))
                .isInstanceOf(ManifestException.class);
        assertThatThrownBy(() -> verifier.verify("not-a-jws", now)).isInstanceOf(ManifestException.class);
    }

    @Test
    void rejectsUnsignedTokens() {
        String jws = signer.sign(manifest());
        String[] parts = jws.split("\\.");
        String noneHeader = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes());

        assertThatThrownBy(() -> verifier.verify(noneHeader + "." + parts[1] + ".", now))
                .isInstanceOf(ManifestException.class);
    }

    @Test
    void publicKeyRoundTripsThroughJwkAndCanBeDerivedFromThePrivateKey() {
        PublicKey derived = Ed25519Keys.publicKeyOf(keys.getPrivate());
        PublicKey decoded = Ed25519Keys.fromJwkX(Ed25519Keys.toJwkX(keys.getPublic()));

        assertThat(Ed25519Keys.toJwkX(derived)).isEqualTo(Ed25519Keys.toJwkX(keys.getPublic()));
        assertThat(decoded.getEncoded()).isEqualTo(keys.getPublic().getEncoded());
        assertThat(signer.keyId()).isEqualTo(Ed25519Keys.keyId(keys.getPublic())).hasSize(16);
    }

    @Test
    void readsOpensslPkcs8PemKeys() {
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";

        String jws = new ManifestSigner(Ed25519Keys.privateKeyFromPem(pem)).sign(manifest());

        assertThat(verifier.verify(jws, now)).isEqualTo(manifest());
        assertThatThrownBy(() -> Ed25519Keys.privateKeyFromPem("garbage")).isInstanceOf(ManifestException.class);
    }
}
