package io.github.kenkanike.meteor.api.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

import io.github.kenkanike.meteor.api.user.AppUser;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Signs mock requests in as a Meteor user, as the Clerk token converter would. */
public final class TestAuth {

    private TestAuth() {
    }

    public static MeteorPrincipal principal(AppUser user) {
        return new MeteorPrincipal(user.getId(), user.getLogin());
    }

    public static RequestPostProcessor as(MeteorPrincipal principal) {
        return authentication(new MeteorAuthentication(principal));
    }
}
