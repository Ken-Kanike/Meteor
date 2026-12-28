package io.github.kenkanike.meteor.api.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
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
class RateLimitApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    UserService users;

    @Test
    void aUserBeyond120CallsAMinuteGets429WithRetryAfter() throws Exception {
        AppUser user = users.signIn(6001, "busy", null);
        MeteorPrincipal me = new MeteorPrincipal(user.getId(), user.getLogin(), new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("OAUTH2_USER")), Map.of("login", "busy"), "login"));

        for (int i = 0; i < 120; i++) {
            mvc.perform(get("/api/v1/me").with(oauth2Login().oauth2User(me))).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/me").with(oauth2Login().oauth2User(me)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void healthIsNotRateLimited() throws Exception {
        for (int i = 0; i < 200; i++) {
            mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        }
    }
}
