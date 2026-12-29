package io.github.kenkanike.meteor.api.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.user.AppUserRepository;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Checks real, signed Clerk-style session tokens against keys served from a local JWKS endpoint. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ClerkTokenTest {

    static final String ISSUER = "https://meteor-test.clerk.accounts.dev";
    static final String WEB = "https://meteor.example.app";
    static final RSAKey KEY = generate("clerk-test");
    static final RSAKey OTHER_KEY = generate("clerk-test");
    static final HttpServer JWKS = serve();

    @Autowired
    MockMvc mvc;

    @Autowired
    AppUserRepository repository;

    @DynamicPropertySource
    static void clerk(DynamicPropertyRegistry registry) {
        registry.add("meteor.clerk.issuer", () -> ISSUER);
        registry.add("meteor.clerk.jwks-url", () -> "http://127.0.0.1:" + JWKS.getAddress().getPort() + "/jwks");
        registry.add("meteor.clerk.authorized-parties", () -> WEB);
    }

    @AfterAll
    static void stop() {
        JWKS.stop(0);
    }

    @Test
    void aValidTokenSignsTheUserInAndCreatesThemOnce() throws Exception {
        String token = token(KEY, claims("user_clerk1").claim("email", "ada@example.com").claim("name", "Ada").build());

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("ada@example.com"))
                .andExpect(jsonPath("$.displayName").value("Ada"));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        org.assertj.core.api.Assertions.assertThat(repository.findByClerkUserId("user_clerk1")).isPresent();
    }

    @Test
    void withoutAnEmailClaimTheUserIsShownByTheirClerkId() throws Exception {
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token(KEY, claims("user_noemail").build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("user_noemail"));
    }

    @Test
    void refusesTokensSignedByAnotherKey() throws Exception {
        expect401(token(OTHER_KEY, claims("user_x").build()));
    }

    @Test
    void refusesTokensFromAnotherIssuer() throws Exception {
        expect401(token(KEY, claims("user_x").issuer("https://evil.clerk.accounts.dev").build()));
    }

    @Test
    void refusesTokensMadeForAnotherSite() throws Exception {
        expect401(token(KEY, claims("user_x").claim("azp", "https://other.example.org").build()));
    }

    @Test
    void refusesExpiredTokens() throws Exception {
        Instant past = Instant.now().minusSeconds(600);
        expect401(token(KEY, claims("user_x").issueTime(Date.from(past.minusSeconds(60)))
                .expirationTime(Date.from(past)).build()));
    }

    @Test
    void refusesSuspendedUsers() throws Exception {
        String token = token(KEY, claims("user_suspended").build());
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        repository.findByClerkUserId("user_suspended").ifPresent(user -> {
            user.setSuspended(true);
            repository.save(user);
        });

        expect401(token(KEY, claims("user_suspended").claim("email", "changed@example.com").build()));
    }

    private void expect401(String token) throws Exception {
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    private static JWTClaimsSet.Builder claims(String subject) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .subject(subject)
                .issuer(ISSUER)
                .claim("azp", WEB)
                .claim("sid", "sess_test")
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now.minusSeconds(5)))
                .expirationTime(Date.from(now.plusSeconds(60)));
    }

    private static String token(RSAKey key, JWTClaimsSet claims) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID())
                .type(JOSEObjectType.JWT).build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static RSAKey generate(String kid) {
        try {
            return new RSAKeyGenerator(2048).keyID(kid).keyUse(KeyUse.SIGNATURE).generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer serve() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] body = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/jwks", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
