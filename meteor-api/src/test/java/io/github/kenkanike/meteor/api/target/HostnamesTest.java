package io.github.kenkanike.meteor.api.target;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class HostnamesTest {

    @ParameterizedTest
    @CsvSource({"API.Example.com,api.example.com", "shop.example.com.,shop.example.com", " a.b.co ,a.b.co"})
    void normalisesHosts(String raw, String expected) {
        assertThat(Hostnames.normalise(raw)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "localhost", "printer.local", "db.internal", "10.0.0.1", "example.com:8080",
        "https://example.com", "user@example.com", "-bad.example.com", "no_underscores.example.com", "example"})
    void rejectsHostsThatCanNotBeVerified(String raw) {
        assertThatThrownBy(() -> Hostnames.normalise(raw)).isInstanceOf(IllegalArgumentException.class);
    }
}
