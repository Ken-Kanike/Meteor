package io.github.kenkanike.meteor.api.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.user.AppUser;
import io.github.kenkanike.meteor.api.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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
        AppUser user = users.signIn("user_2002", "tester@example.com", "Test User");
        return TestAuth.principal(user);
    }

    @Test
    void apiCallsWithoutATokenGet401NotARedirect() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void withoutAClerkInstanceEveryTokenIsRefused() throws Exception {
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer eyJhbGciOiJSUzI1NiJ9.e30.c2ln"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void signedInUsersSeeTheirProfile() throws Exception {
        mvc.perform(get("/api/v1/me").with(TestAuth.as(signedIn())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("tester@example.com"))
                .andExpect(jsonPath("$.displayName").value("Test User"));
    }

    @Test
    void writesNeedNoCsrfTokenBecauseNoCookieIsUsed() throws Exception {
        mvc.perform(post("/api/v1/runners").with(TestAuth.as(signedIn()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Laptop\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void healthIsPublicAndResponsesCarrySecurityHeaders() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }
}
