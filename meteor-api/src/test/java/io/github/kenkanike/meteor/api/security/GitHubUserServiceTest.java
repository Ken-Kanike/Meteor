package io.github.kenkanike.meteor.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.kenkanike.meteor.api.user.AppUser;
import io.github.kenkanike.meteor.api.user.UserService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

class GitHubUserServiceTest {

    private final UserService users = mock(UserService.class);
    private final GitHubUserService service = new GitHubUserService(request -> null, users);

    private static OAuth2User profile(Map<String, Object> attributes) {
        return new DefaultOAuth2User(List.of(new SimpleGrantedAuthority("OAUTH2_USER")), attributes, "login");
    }

    @Test
    void mapsAGitHubProfileToAMeteorUser() {
        AppUser stored = new AppUser(42, "octo", "Octo Cat", Instant.EPOCH);
        when(users.signIn(42, "octo", "Octo Cat")).thenReturn(stored);

        MeteorPrincipal principal = service.toPrincipal(profile(Map.of("id", 42, "login", "octo", "name", "Octo Cat")));

        assertThat(principal.userId()).isEqualTo(stored.getId());
        assertThat(principal.login()).isEqualTo("octo");
        assertThat(principal.getName()).isEqualTo(stored.getId().toString());
    }

    @Test
    void rejectsIncompleteProfiles() {
        assertThatThrownBy(() -> service.toPrincipal(profile(Map.of("login", "octo"))))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void rejectsSuspendedAccounts() {
        AppUser suspended = new AppUser(7, "spammer", null, Instant.EPOCH);
        suspended.setSuspended(true);
        when(users.signIn(anyLong(), anyString(), any())).thenReturn(suspended);

        assertThatThrownBy(() -> service.toPrincipal(profile(Map.of("id", 7, "login", "spammer"))))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .hasMessageContaining("suspended");
    }
}
