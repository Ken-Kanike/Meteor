package io.github.kenkanike.meteor.api.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.kenkanike.meteor.api.TestSecrets;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SecretCipherTest {

    private final SecretCipher cipher = new SecretCipher(TestSecrets.randomKey());

    @Test
    void roundTripsAndNeverStoresThePlainValue() {
        byte[] sealed = cipher.encrypt("gsk_example_key_value", "ai-key/u1/groq");

        assertThat(new String(sealed, StandardCharsets.ISO_8859_1)).doesNotContain("gsk_example_key_value");
        assertThat(cipher.decrypt(sealed, "ai-key/u1/groq")).isEqualTo("gsk_example_key_value");
    }

    @Test
    void usesAFreshNonceEachTime() {
        assertThat(cipher.encrypt("same", "c")).isNotEqualTo(cipher.encrypt("same", "c"));
    }

    @Test
    void aValueOnlyDecryptsInTheContextItWasSavedFor() {
        byte[] sealed = cipher.encrypt("secret", "ai-key/u1/gemini");

        assertThatThrownBy(() -> cipher.decrypt(sealed, "ai-key/u2/gemini")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesAChangedValueOrAnotherServersKey() {
        byte[] sealed = cipher.encrypt("secret", "c");
        byte[] changed = sealed.clone();
        changed[changed.length - 1] ^= 1;

        assertThatThrownBy(() -> cipher.decrypt(changed, "c")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SecretCipher(TestSecrets.randomKey()).decrypt(sealed, "c"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void withoutAKeyNothingCanBeSaved() {
        SecretCipher off = new SecretCipher("");

        assertThat(off.configured()).isFalse();
        assertThatThrownBy(() -> off.encrypt("x", "c")).isInstanceOf(SecretCipher.SecretsNotConfiguredException.class);
    }

    @Test
    void refusesAKeyOfTheWrongLength() {
        assertThatThrownBy(() -> new SecretCipher("c2hvcnQ=")).hasMessageContaining("32 bytes");
    }
}
