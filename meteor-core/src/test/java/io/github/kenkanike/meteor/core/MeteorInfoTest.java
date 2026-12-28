package io.github.kenkanike.meteor.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MeteorInfoTest {

    @Test
    void userAgentNamesMeteorVersionAndRun() {
        assertThat(MeteorInfo.userAgent("0.1.0", "42")).isEqualTo("Meteor/0.1.0 (run 42)");
    }

    @Test
    void userAgentRejectsBlankValues() {
        assertThatThrownBy(() -> MeteorInfo.userAgent(" ", "42")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MeteorInfo.userAgent("0.1.0", null)).isInstanceOf(IllegalArgumentException.class);
    }
}
