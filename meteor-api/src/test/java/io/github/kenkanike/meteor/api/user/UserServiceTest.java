package io.github.kenkanike.meteor.api.user;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserServiceTest {

    @Autowired
    UserService service;

    @Autowired
    AppUserRepository repository;

    @Test
    void createsAUserOnFirstSignInAndRefreshesTheProfileLater() {
        AppUser first = service.signIn("user_1001", "old-login", "Old Name");
        AppUser again = service.signIn("user_1001", "new-login", "New Name");

        assertThat(again.getId()).isEqualTo(first.getId());
        AppUser stored = repository.findByClerkUserId("user_1001").orElseThrow();
        assertThat(stored.getLogin()).isEqualTo("new-login");
        assertThat(stored.getDisplayName()).isEqualTo("New Name");
    }
}
