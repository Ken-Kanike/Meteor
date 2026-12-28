package io.github.kenkanike.meteor.api.runner;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RunnerTokensTest {

    @Test
    void tokensAreLongRandomAndPrefixed() {
        String a = RunnerTokens.newToken();
        String b = RunnerTokens.newToken();

        assertThat(a).isNotEqualTo(b).startsWith("mtr_");
        assertThat(RunnerTokens.looksValid(a)).isTrue();
    }

    @Test
    void hashIsStableHexSha256() {
        assertThat(RunnerTokens.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void rejectsMalformedTokens() {
        assertThat(RunnerTokens.looksValid(null)).isFalse();
        assertThat(RunnerTokens.looksValid("abc")).isFalse();
        assertThat(RunnerTokens.looksValid("mtr_short")).isFalse();
    }
}
