package io.github.kenkanike.meteor.api.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.user.AppUser;
import io.github.kenkanike.meteor.api.user.UserService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiSecurityTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    UserService users;

    private MeteorPrincipal signedIn() {
        AppUser user = users.signIn(2002, "tester", "Test User");
        DefaultOAuth2User github = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("OAUTH2_USER")), Map.of("login", "tester"), "login");
        return new MeteorPrincipal(user.getId(), user.getLogin(), github);
    }

    @Test
    void apiCallsWithoutASessionGet401NotARedirect() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void signedInUsersSeeTheirProfile() throws Exception {
        mvc.perform(get("/api/v1/me").with(oauth2Login().oauth2User(signedIn())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("tester"))
                .andExpect(jsonPath("$.displayName").value("Test User"));
    }

    @Test
    void stateChangingRequestsNeedTheCsrfToken() throws Exception {
        MeteorPrincipal me = signedIn();
        mvc.perform(post("/api/v1/logout").with(oauth2Login().oauth2User(me)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/logout").with(oauth2Login().oauth2User(me)).with(csrf()))
                .andExpect(status().isNoContent());
    }

    @Test
    void healthIsPublicAndResponsesCarrySecurityHeaders() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }
}
