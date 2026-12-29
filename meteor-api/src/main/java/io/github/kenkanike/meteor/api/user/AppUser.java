package io.github.kenkanike.meteor.api.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A person who signs in through Clerk.
 */
@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    private UUID id;

    @Column(name = "clerk_user_id", nullable = false, unique = true)
    private String clerkUserId;

    @Column(nullable = false)
    private String login;

    @Column(name = "display_name")
    private String displayName;

    @Column(nullable = false)
    private boolean suspended;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AppUser() {
    }

    public AppUser(String clerkUserId, String login, String displayName, Instant now) {
        this.id = UUID.randomUUID();
        this.clerkUserId = clerkUserId;
        this.login = login;
        this.displayName = displayName;
        this.createdAt = now;
    }

    /**
     * Updates the profile fields that may change between sign-ins.
     *
     * @param newLogin current email address, or the Clerk user id when the token carries none
     * @param newDisplayName current display name
     */
    public void refreshProfile(String newLogin, String newDisplayName) {
        this.login = newLogin;
        this.displayName = newDisplayName;
    }

    public UUID getId() {
        return id;
    }

    public String getClerkUserId() {
        return clerkUserId;
    }

    public String getLogin() {
        return login;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isSuspended() {
        return suspended;
    }

    public void setSuspended(boolean suspended) {
        this.suspended = suspended;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
