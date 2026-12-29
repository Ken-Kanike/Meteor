package io.github.kenkanike.meteor.api.security;

import io.github.kenkanike.meteor.api.ai.AiVendor;
import io.github.kenkanike.meteor.api.runner.RunnerService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.preauth.AbstractPreAuthenticatedProcessingFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Web security for the api.
 *
 * <p>People sign in with Clerk in the web app, which sends the Clerk session token as a bearer token on every call.
 * The api checks the token's signature against Clerk's published keys and keeps no session of its own. Calls without
 * a valid token get 401. Runners use a separate chain with their own pairing tokens.
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain runnerSecurity(HttpSecurity http, RunnerService runners) throws Exception {
        http
                .securityMatcher("/api/v1/runner/**")
                .authorizeHttpRequests(auth -> auth.anyRequest().hasRole("RUNNER"))
                .addFilterBefore(new RunnerTokenFilter(runners), AbstractPreAuthenticatedProcessingFilter.class)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .csrf(csrf -> csrf.disable())
                .requestCache(cache -> cache.disable());
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain webSecurity(HttpSecurity http, ClerkUserConverter clerkUsers,
                                    @Value("${meteor.web-origin}") String webOrigin) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/actuator/prometheus", "/.well-known/**", "/v3/api-docs/**",
                                "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(clerkUsers))
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                // Calls carry the Clerk token in the Authorization header, never in a cookie, so a cross-site form
                // can't act for the user and CSRF tokens add nothing.
                .csrf(csrf -> csrf.disable())
                .requestCache(cache -> cache.disable())
                .cors(cors -> cors.configurationSource(corsSource(webOrigin)))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true)));
        return http.build();
    }

    private static CorsConfigurationSource corsSource(String webOrigin) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(webOrigin));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        List<String> headers = new ArrayList<>(List.of("Authorization", "Content-Type", "If-Match",
                AiVendor.FIRST_HEADER));
        for (AiVendor vendor : AiVendor.values()) {
            headers.add(vendor.header());
        }
        config.setAllowedHeaders(headers);
        config.setExposedHeaders(List.of("ETag", "Retry-After"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
