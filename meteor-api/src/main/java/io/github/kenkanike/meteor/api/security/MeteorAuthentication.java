package io.github.kenkanike.meteor.api.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * A person signed in through Clerk. The principal is the Meteor user the Clerk session belongs to.
 */
public class MeteorAuthentication extends AbstractAuthenticationToken {

    private final MeteorPrincipal principal;

    public MeteorAuthentication(MeteorPrincipal principal) {
        super(List.of(new SimpleGrantedAuthority("ROLE_USER")));
        this.principal = principal;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return "";
    }

    @Override
    public MeteorPrincipal getPrincipal() {
        return principal;
    }
}
