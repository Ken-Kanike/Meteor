package io.github.kenkanike.meteor.api.web;

import io.github.kenkanike.meteor.api.runner.RunnerTokens;
import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import io.github.kenkanike.meteor.api.security.RunnerAuthentication;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Applies {@link RateLimits} to every api call, keyed by user, runner or (for anonymous calls) a hash of the IP.
 * Over-limit calls get 429 with a Retry-After header.
 */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RateLimits limits;

    public RateLimitInterceptor(RateLimits limits) {
        this.limits = limits;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = request.getRequestURI();
        RateLimits.Limit limit = path.startsWith("/api/v1/runner/") ? RateLimits.Limit.RUNNER
                : path.matches("/api/v1/targets/[^/]+/verify") ? RateLimits.Limit.VERIFY
                : RateLimits.Limit.API;
        long wait = limits.tryConsume(limit, caller(request));
        if (wait == 0) {
            return true;
        }
        response.setStatus(429);
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(wait));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"title\":\"Too Many Requests\",\"status\":429,"
                + "\"detail\":\"Slow down and try again in " + wait + " seconds.\"}");
        return false;
    }

    private static String caller(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof RunnerAuthentication runner) {
            return "runner:" + runner.runnerId();
        }
        if (auth != null && auth.getPrincipal() instanceof MeteorPrincipal me) {
            return "user:" + me.userId();
        }
        return "ip:" + RunnerTokens.hash(request.getRemoteAddr());
    }
}
