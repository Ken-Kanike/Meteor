package io.github.kenkanike.meteor.api.security;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.user.OAuth2User;

/**
 * A signed-in Meteor user. Wraps the GitHub profile and adds the Meteor user id.
 *
 * @param userId Meteor user id
 * @param login GitHub login
 * @param delegate the GitHub profile
 */
public record MeteorPrincipal(UUID userId, String login, OAuth2User delegate) implements OAuth2User {

    @Override
    public Map<String, Object> getAttributes() {
        return delegate.getAttributes();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return delegate.getAuthorities();
    }

    @Override
    public String getName() {
        return userId.toString();
    }
}
