package io.github.kenkanike.meteor.api.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where the api checks Clerk session tokens.
 *
 * @param issuer the Clerk instance's Frontend API URL, such as {@code https://example.clerk.accounts.dev}; blank
 *               means sign-in is not set up and every signed-in call answers 401
 * @param jwksUrl where Clerk publishes its signing keys; defaults to {@code <issuer>/.well-known/jwks.json}
 * @param authorizedParties web origins allowed in a token's {@code azp} claim
 */
@ConfigurationProperties("meteor.clerk")
public record ClerkProperties(String issuer, String jwksUrl, List<String> authorizedParties) {

    public ClerkProperties {
        issuer = issuer == null ? "" : stripSlash(issuer.strip());
        jwksUrl = jwksUrl == null || jwksUrl.isBlank()
                ? (issuer.isEmpty() ? "" : issuer + "/.well-known/jwks.json")
                : jwksUrl.strip();
        authorizedParties = authorizedParties == null ? List.of()
                : authorizedParties.stream().map(String::strip).filter(s -> !s.isEmpty())
                        .map(ClerkProperties::stripSlash).toList();
    }

    /** Whether a Clerk instance is set up. */
    public boolean configured() {
        return !issuer.isEmpty();
    }

    private static String stripSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
