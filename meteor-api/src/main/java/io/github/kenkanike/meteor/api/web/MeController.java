package io.github.kenkanike.meteor.api.web;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import io.github.kenkanike.meteor.api.user.AppUser;
import io.github.kenkanike.meteor.api.user.UserService;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in user.
 */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final UserService users;

    public MeController(UserService users) {
        this.users = users;
    }

    @GetMapping
    public Me me(@AuthenticationPrincipal MeteorPrincipal principal) {
        AppUser user = users.get(principal.userId());
        return new Me(user.getId(), user.getLogin(), user.getDisplayName());
    }

    /**
     * Profile shown in the web app.
     *
     * @param id Meteor user id
     * @param login email address, or the Clerk user id when the session token carries no email
     * @param displayName display name, may be null
     */
    public record Me(UUID id, String login, String displayName) {
    }
}
