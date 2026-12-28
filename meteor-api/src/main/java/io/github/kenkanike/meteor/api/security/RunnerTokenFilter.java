package io.github.kenkanike.meteor.api.security;

import io.github.kenkanike.meteor.api.runner.RunnerService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates runner calls from their {@code Authorization: Bearer mtr_...} header.
 */
public class RunnerTokenFilter extends OncePerRequestFilter {

    /** Header in which the runner reports its version. */
    public static final String VERSION_HEADER = "X-Meteor-Runner-Version";

    private final RunnerService runners;

    public RunnerTokenFilter(RunnerService runners) {
        this.runners = runners;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            runners.authenticate(header.substring(7).strip(), request.getHeader(VERSION_HEADER))
                    .ifPresent(runner -> SecurityContextHolder.getContext().setAuthentication(
                            new RunnerAuthentication(runner.getId(), runner.getUserId())));
        }
        chain.doFilter(request, response);
    }
}
