package io.github.kenkanike.meteor.api.security;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Checks Clerk session tokens: an RS256 signature from the instance's published keys, the issuer, the expiry, and,
 * when the token names one, that the web origin it was made for is ours.
 */
@Configuration
@EnableConfigurationProperties(ClerkProperties.class)
public class ClerkJwtConfig {

    private static final Logger LOG = LoggerFactory.getLogger(ClerkJwtConfig.class);

    @Bean
    JwtDecoder clerkJwtDecoder(ClerkProperties clerk) {
        if (!clerk.configured()) {
            LOG.warn("CLERK_ISSUER is not set, so nobody can sign in");
            return token -> {
                throw new BadJwtException("sign-in is not set up on this server");
            };
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(clerk.jwksUrl())
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(clerk.issuer()),
                authorizedParty(clerk.authorizedParties())));
        return decoder;
    }

    /**
     * Clerk puts the origin that asked for the token in {@code azp}. Rejecting other origins stops a token made for
     * another site on the same Clerk instance from being used here.
     */
    static OAuth2TokenValidator<Jwt> authorizedParty(List<String> allowed) {
        return jwt -> {
            String azp = jwt.getClaimAsString("azp");
            if (azp == null || allowed.isEmpty() || allowed.contains(azp)) {
                return OAuth2TokenValidatorResult.success();
            }
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "the token was made for another site", null));
        };
    }
}
