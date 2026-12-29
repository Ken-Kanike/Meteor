package io.github.kenkanike.meteor.api.user;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and looks up Meteor users from their Clerk identity.
 */
@Service
public class UserService {

    private final AppUserRepository users;
    private final Clock clock;

    public UserService(AppUserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    /**
     * Finds the user for a Clerk account, creating them on first sign-in and refreshing their profile otherwise.
     *
     * @param clerkUserId Clerk's user id, such as {@code user_2abc}, which never changes
     * @param login current email address, or the Clerk user id when none is known
     * @param displayName current display name, may be null
     * @return the stored user
     */
    @Transactional
    public AppUser signIn(String clerkUserId, String login, String displayName) {
        return users.findByClerkUserId(clerkUserId)
                .map(user -> {
                    if (!login.equals(user.getLogin()) || !java.util.Objects.equals(displayName, user.getDisplayName())) {
                        user.refreshProfile(login, displayName);
                    }
                    return user;
                })
                .orElseGet(() -> users.save(new AppUser(clerkUserId, login, displayName, Instant.now(clock))));
    }

    /**
     * Loads a user by Meteor id.
     *
     * @param id user id
     * @return the user
     * @throws UserNotFoundException when no such user exists
     */
    @Transactional(readOnly = true)
    public AppUser get(UUID id) {
        return users.findById(id).orElseThrow(UserNotFoundException::new);
    }

    /** Thrown when a signed-in session points at a user that no longer exists. */
    public static class UserNotFoundException extends RuntimeException {
        public UserNotFoundException() {
            super("user not found");
        }
    }
}
