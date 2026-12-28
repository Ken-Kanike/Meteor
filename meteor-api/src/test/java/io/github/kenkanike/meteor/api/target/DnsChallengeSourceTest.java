package io.github.kenkanike.meteor.api.target;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DnsChallengeSourceTest {

    @Test
    void unquotesTxtValuesAndJoinsSplitStrings() {
        assertThat(DnsChallengeSource.unquote("\"meteor-verify=abc\"")).isEqualTo("meteor-verify=abc");
        assertThat(DnsChallengeSource.unquote("\"meteor-verify=\" \"abc\"")).isEqualTo("meteor-verify=abc");
        assertThat(DnsChallengeSource.unquote("plain")).isEqualTo("plain");
    }
}
