package io.github.kenkanike.meteor.api.security;

import java.security.Principal;
import java.util.UUID;

/**
 * A signed-in Meteor user.
 *
 * @param userId Meteor user id
 * @param login what the web app shows for the user, such as their email address
 */
public record MeteorPrincipal(UUID userId, String login) implements Principal {

    @Override
    public String getName() {
        return userId.toString();
    }
}
