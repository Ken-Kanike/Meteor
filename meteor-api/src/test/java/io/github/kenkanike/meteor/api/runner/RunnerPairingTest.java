package io.github.kenkanike.meteor.api.runner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.audit.AuditEventRepository;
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
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RunnerPairingTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    UserService users;

    @Autowired
    RunnerRepository runners;

    @Autowired
    AuditEventRepository audit;

    private MeteorPrincipal user(long githubId) {
        AppUser user = users.signIn(githubId, "user" + githubId, null);
        return new MeteorPrincipal(user.getId(), user.getLogin(), new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("OAUTH2_USER")), Map.of("login", user.getLogin()), "login"));
    }

    private String pair(MeteorPrincipal me) throws Exception {
        String body = mvc.perform(post("/api/v1/runners").with(oauth2Login().oauth2User(me)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"laptop\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.runner.name").value("laptop"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    @Test
    void pairedRunnerCanCallRunnerEndpointsAndTheTokenIsStoredOnlyAsAHash() throws Exception {
        MeteorPrincipal me = user(3001);
        String token = pair(me);

        assertThat(token).startsWith("mtr_").hasSize(47);
        assertThat(runners.findByTokenHash(RunnerTokens.hash(token))).isPresent();
        assertThat(runners.findAll()).noneMatch(r -> r.getName().contains(token));

        mvc.perform(get("/api/v1/runner/whoami").header("Authorization", "Bearer " + token)
                        .header("X-Meteor-Runner-Version", "0.1.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runnerId").isNotEmpty());
        assertThat(runners.findByTokenHash(RunnerTokens.hash(token)).orElseThrow().getVersion()).isEqualTo("0.1.0");
        assertThat(audit.findByUserIdOrderByAtDesc(me.userId())).extracting("action").contains("runner.paired");
    }

    @Test
    void runnerEndpointsRejectMissingWrongAndRevokedTokens() throws Exception {
        mvc.perform(get("/api/v1/runner/whoami")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/runner/whoami").header("Authorization", "Bearer mtr_nope"))
                .andExpect(status().isUnauthorized());

        MeteorPrincipal me = user(3002);
        String token = pair(me);
        String id = runners.findByTokenHash(RunnerTokens.hash(token)).orElseThrow().getId().toString();

        mvc.perform(delete("/api/v1/runners/" + id).with(oauth2Login().oauth2User(me)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/runner/whoami").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void usersCanNotRevokeSomeoneElsesRunner() throws Exception {
        MeteorPrincipal owner = user(3003);
        MeteorPrincipal other = user(3004);
        String token = pair(owner);
        String id = runners.findByTokenHash(RunnerTokens.hash(token)).orElseThrow().getId().toString();

        mvc.perform(delete("/api/v1/runners/" + id).with(oauth2Login().oauth2User(other)).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void signedInPeopleCanNotCallRunnerEndpoints() throws Exception {
        mvc.perform(get("/api/v1/runner/whoami").with(oauth2Login().oauth2User(user(3005))))
                .andExpect(status().isForbidden());
    }
}
