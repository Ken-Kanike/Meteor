package io.github.kenkanike.meteor.core.redact;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RedactorTest {

    // Values below are made up and only shaped like real secrets.
    private static final String FAKE_JWT = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NSJ9.c2lnbmF0dXJlLXRlc3Q";

    @Test
    void removesAuthorizationValuesButKeepsTheirNames() {
        String out = Redactor.redact("Authorization: Bearer abcdefghij123456\nAccept: application/json");

        assertThat(out).contains("Authorization: ").contains(Redactor.MASK).doesNotContain("abcdefghij123456")
                .contains("Accept: application/json");
    }

    @Test
    void removesJsonAndYamlFieldsWithSensitiveNames() {
        String json = "{\"username\": \"sam\", \"password\": \"hunter2\", \"client_secret\": \"s3cr3t\"}";
        String yaml = "components:\n  example:\n    apiKey: live-value-123\n    name: orders\n";

        assertThat(Redactor.redact(json)).contains("\"username\": \"sam\"")
                .contains("\"password\": \"[REDACTED]\"").doesNotContain("hunter2").doesNotContain("s3cr3t");
        assertThat(Redactor.redact(yaml)).contains("apiKey: [REDACTED]").contains("name: orders");
    }

    @Test
    void keepsYamlBlocksWhoseNameLooksSensitive() {
        String yaml = "securitySchemes:\n  bearerToken:\n    type: http\n";

        assertThat(Redactor.redact(yaml)).isEqualTo(yaml);
    }

    @Test
    void removesTokensJwtsKnownKeyFormatsAndEmails() {
        String text = "token in url https://api.example.com/v1/orders?id=7&access_token=abc123xyz&page=2 "
                + FAKE_JWT + " sk-" + "a".repeat(24) + " contact ops@example.com";

        String out = Redactor.redact(text);

        assertThat(out).contains("id=7").contains("access_token=[REDACTED]").contains("page=2")
                .doesNotContain(FAKE_JWT).doesNotContain("sk-aaaa").doesNotContain("ops@example.com")
                .contains("[email]");
    }

    @Test
    void removesPasswordsInUrlsAndPrivateKeyBlocks() {
        String header = "-----BEGIN " + "PRIVATE KEY-----";
        String text = "postgres://app:pa55word@db.example.com/shop\n" + header + "\nMIIEvQIBAD\n-----END PRIVATE KEY-----";

        String out = Redactor.redact(text);

        assertThat(out).contains("postgres://[REDACTED]@db.example.com/shop").doesNotContain("pa55word")
                .doesNotContain("MIIEvQIBAD");
    }

    @Test
    void removesSensitiveHeaderValuesInJmxFiles() {
        String jmx = """
                <elementProp name="" elementType="Header">
                  <stringProp name="Header.name">X-Api-Key</stringProp>
                  <stringProp name="Header.value">live-key-value</stringProp>
                </elementProp>
                <stringProp name="HTTPSampler.domain">shop.example.com</stringProp>""";

        String out = Redactor.redact(jmx);

        assertThat(out).doesNotContain("live-key-value").contains("X-Api-Key").contains("shop.example.com");
    }

    @Test
    void countsFindingsAndLeavesCleanTextAlone() {
        String clean = "paths:\n  /orders:\n    get:\n      summary: List orders\n";

        assertThat(Redactor.redact(clean)).isEqualTo(clean);
        assertThat(Redactor.countFindings(clean)).isZero();
        assertThat(Redactor.countFindings("password: x\nAuthorization: Bearer abcdefghijk")).isGreaterThanOrEqualTo(2);
        assertThat(Redactor.redact(null)).isNull();
    }
}
