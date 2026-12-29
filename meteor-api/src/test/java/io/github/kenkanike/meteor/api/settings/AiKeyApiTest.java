package io.github.kenkanike.meteor.api.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestSecrets;
import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.ai.FakeAiServer;
import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import io.github.kenkanike.meteor.api.security.TestAuth;
import io.github.kenkanike.meteor.api.user.UserService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AiKeyApiTest {

    static final String GROQ_KEY = "gsk_ThisIsAFakeGroqKeyForTests0001";
    static final FakeAiServer AI = start();

    static FakeAiServer start() {
        try {
            return new FakeAiServer();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        registry.add("meteor.secrets.key", TestSecrets::randomKey);
        registry.add("meteor.ai.groq.base-url", () -> AI.baseUrl("groq"));
    }

    @AfterAll
    static void stop() {
        AI.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    UserService users;

    @Autowired
    JdbcTemplate jdbc;

    private MeteorPrincipal user(String id) {
        return TestAuth.principal(users.signIn(id, id + "@example.com", null));
    }

    private void save(MeteorPrincipal me, String provider, String key) throws Exception {
        mvc.perform(put("/api/v1/settings/ai-keys/" + provider).with(TestAuth.as(me))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"apiKey\": \"" + key + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true));
    }

    @Test
    void savesAKeyWithoutEverSendingItBackOrStoringItInPlainText() throws Exception {
        MeteorPrincipal me = user("user_keys1");

        save(me, "groq", GROQ_KEY);

        String listed = mvc.perform(get("/api/v1/settings/ai-keys").with(TestAuth.as(me)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storageReady").value(true))
                .andExpect(jsonPath("$.keys[0].provider").value("gemini"))
                .andExpect(jsonPath("$.keys[0].saved").value(false))
                .andExpect(jsonPath("$.keys[1].provider").value("groq"))
                .andExpect(jsonPath("$.keys[1].saved").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(listed).doesNotContain(GROQ_KEY);

        byte[] stored = jdbc.queryForObject("select ciphertext from user_ai_key where user_id = ?", byte[].class,
                me.userId());
        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain(GROQ_KEY);

        mvc.perform(get("/api/v1/ai/status").with(TestAuth.as(me)))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.providers.gemini").value("NO_KEY"))
                .andExpect(jsonPath("$.providers.groq").value("CLOSED"));
    }

    @Test
    void aiIsOffUntilAKeyIsSaved() throws Exception {
        mvc.perform(get("/api/v1/ai/status").with(TestAuth.as(user("user_keys2"))))
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void replacesAndRemovesAKey() throws Exception {
        MeteorPrincipal me = user("user_keys3");
        save(me, "gemini", "AIzaFakeGeminiKeyForTests000000001");
        save(me, "gemini", "AIzaFakeGeminiKeyForTests000000002");

        assertThat(jdbc.queryForObject("select count(*) from user_ai_key where user_id = ?", Integer.class,
                me.userId())).isEqualTo(1);

        mvc.perform(delete("/api/v1/settings/ai-keys/gemini").with(TestAuth.as(me))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/settings/ai-keys").with(TestAuth.as(me)))
                .andExpect(jsonPath("$.keys[0].saved").value(false));
    }

    @Test
    void keysArePrivateToEachPerson() throws Exception {
        MeteorPrincipal owner = user("user_keys4");
        save(owner, "groq", GROQ_KEY);

        mvc.perform(get("/api/v1/settings/ai-keys").with(TestAuth.as(user("user_keys5"))))
                .andExpect(jsonPath("$.keys[1].saved").value(false));
    }

    @Test
    void refusesKeysThatDontLookLikeKeysAndUnknownProviders() throws Exception {
        MeteorPrincipal me = user("user_keys6");
        mvc.perform(put("/api/v1/settings/ai-keys/groq").with(TestAuth.as(me))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"apiKey\": \"short key\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/settings/ai-keys/openai").with(TestAuth.as(me))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"apiKey\": \"" + GROQ_KEY + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checksASavedKeyAgainstTheProvider() throws Exception {
        MeteorPrincipal me = user("user_keys7");
        save(me, "groq", GROQ_KEY);
        AI.reply("groq", "OK");

        mvc.perform(post("/api/v1/settings/ai-keys/groq/check").with(TestAuth.as(me)))
                .andExpect(jsonPath("$.ok").value(true));
        assertThat(AI.authorizations).contains("Bearer " + GROQ_KEY);
        mvc.perform(post("/api/v1/settings/ai-keys/groq/check").with(TestAuth.as(me)))
                .andExpect(jsonPath("$.ok").value(false));
        mvc.perform(post("/api/v1/settings/ai-keys/gemini/check").with(TestAuth.as(me)))
                .andExpect(jsonPath("$.ok").value(false));
    }

    @Test
    void signedOutCallersGet401() throws Exception {
        mvc.perform(get("/api/v1/settings/ai-keys")).andExpect(status().isUnauthorized());
    }
}
