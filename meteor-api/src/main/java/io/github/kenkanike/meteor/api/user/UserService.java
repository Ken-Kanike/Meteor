package io.github.kenkanike.meteor.api.user;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates and looks up Meteor users from their GitHub identity.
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
     * Finds the user for a GitHub account, creating them on first sign-in and refreshing their profile otherwise.
     *
     * @param githubId GitHub's numeric account id, which never changes
     * @param login current GitHub login
     * @param displayName current display name, may be null
     * @return the stored user
     */
    @Transactional
    public AppUser signIn(long githubId, String login, String displayName) {
        return users.findByGithubId(githubId)
                .map(user -> {
                    user.refreshProfile(login, displayName);
                    return user;
                })
                .orElseGet(() -> users.save(new AppUser(githubId, login, displayName, Instant.now(clock))));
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
