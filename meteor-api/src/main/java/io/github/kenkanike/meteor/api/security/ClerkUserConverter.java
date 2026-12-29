package io.github.kenkanike.meteor.api.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.kenkanike.meteor.api.user.AppUser;
import io.github.kenkanike.meteor.api.user.UserService;
import java.time.Duration;
import java.util.Objects;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Turns a checked Clerk session token into a Meteor user, creating the user on first sign-in.
 *
 * <p>The token's {@code sub} is the Clerk user id. The optional {@code email} and {@code name} claims come from the
 * instance's session token template; without them the user is shown by their Clerk id. Lookups are cached for a
 * short while so a busy page doesn't write to the database on every call.
 */
@Component
public class ClerkUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserService users;
    private final Cache<Profile, Known> known = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(2)).maximumSize(10_000).build();

    public ClerkUserConverter(UserService users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String clerkId = jwt.getSubject();
        if (clerkId == null || clerkId.isBlank()) {
            throw new BadJwtException("the token names no user");
        }
        Profile profile = new Profile(clerkId, clean(jwt.getClaimAsString("email"), 100),
                clean(jwt.getClaimAsString("name"), 200));
        Known user = known.get(profile, p -> {
            AppUser stored = users.signIn(p.clerkId(), p.email() == null ? p.clerkId() : p.email(), p.name());
            return new Known(new MeteorPrincipal(stored.getId(), stored.getLogin()), stored.isSuspended());
        });
        if (user.suspended()) {
            throw new DisabledException("this account is suspended");
        }
        return new MeteorAuthentication(user.principal());
    }

    private static String clean(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        return stripped.length() > max ? stripped.substring(0, max) : stripped;
    }

    private record Profile(String clerkId, String email, String name) {
        Profile {
            Objects.requireNonNull(clerkId);
        }
    }

    private record Known(MeteorPrincipal principal, boolean suspended) {
    }
}
