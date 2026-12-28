package io.github.kenkanike.meteor.api.security;

import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * An authenticated runner, identified by its pairing token.
 */
public class RunnerAuthentication extends AbstractAuthenticationToken {

    private final UUID runnerId;
    private final UUID userId;

    public RunnerAuthentication(UUID runnerId, UUID userId) {
        super(List.of(new SimpleGrantedAuthority("ROLE_RUNNER")));
        this.runnerId = runnerId;
        this.userId = userId;
        setAuthenticated(true);
    }

    public UUID runnerId() {
        return runnerId;
    }

    public UUID userId() {
        return userId;
    }

    @Override
    public Object getCredentials() {
        return "";
    }

    @Override
    public Object getPrincipal() {
        return runnerId;
    }
}
