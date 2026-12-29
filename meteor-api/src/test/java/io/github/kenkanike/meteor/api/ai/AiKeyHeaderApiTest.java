package io.github.kenkanike.meteor.api.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import io.github.kenkanike.meteor.api.security.TestAuth;
import io.github.kenkanike.meteor.api.user.UserService;
import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** AI keys come with each request from the browser and are used for that request only. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class AiKeyHeaderApiTest {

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
    static void ai(DynamicPropertyRegistry registry) {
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

    @Test
    void aiIsOnOnlyForRequestsThatCarryAKey() throws Exception {
        MeteorPrincipal me = user("user_hdr1");

        mvc.perform(get("/api/v1/ai/status").with(TestAuth.as(me)))
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.providers.groq").value("NO_KEY"));
        mvc.perform(get("/api/v1/ai/status").with(TestAuth.as(me)).header("X-Meteor-Groq-Key", GROQ_KEY))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.providers.gemini").value("NO_KEY"))
                .andExpect(jsonPath("$.providers.groq").value("CLOSED"));
    }

    @Test
    void checksAKeyWithoutKeepingOrLoggingIt(CapturedOutput output) throws Exception {
        MeteorPrincipal me = user("user_hdr2");
        AI.reply("groq", "OK");

        String body = mvc.perform(post("/api/v1/ai/key-check/groq").with(TestAuth.as(me))
                        .header("X-Meteor-Groq-Key", GROQ_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(AI.authorizations).contains("Bearer " + GROQ_KEY);

        mvc.perform(post("/api/v1/ai/key-check/groq").with(TestAuth.as(me)).header("X-Meteor-Groq-Key", GROQ_KEY))
                .andExpect(jsonPath("$.ok").value(false));
        mvc.perform(post("/api/v1/ai/key-check/gemini").with(TestAuth.as(me)))
                .andExpect(jsonPath("$.ok").value(false));

        assertThat(body).doesNotContain(GROQ_KEY);
        assertThat(output.getAll()).doesNotContain(GROQ_KEY);
        Integer stored = jdbc.queryForObject(
                "select count(*) from audit_event where subject like ?", Integer.class, "%" + GROQ_KEY + "%");
        assertThat(stored).isZero();
    }

    @Test
    void refusesAHeaderThatIsNotAKeyAndUnknownProviders() throws Exception {
        MeteorPrincipal me = user("user_hdr3");
        mvc.perform(get("/api/v1/ai/status").with(TestAuth.as(me)).header("X-Meteor-Gemini-Key", "not a key"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/ai/key-check/nosuch").with(TestAuth.as(me)).header("X-Meteor-Groq-Key", GROQ_KEY))
                .andExpect(status().isBadRequest());
    }

    @Test
    void readsEveryProvidersKeyFromItsOwnHeader() throws Exception {
        MeteorPrincipal me = user("user_hdr4");
        for (AiVendor vendor : AiVendor.values()) {
            mvc.perform(get("/api/v1/ai/status").with(TestAuth.as(me))
                            .header(vendor.header(), "sk-aFakeKeyForTests_0001"))
                    .andExpect(jsonPath("$.available").value(true))
                    .andExpect(jsonPath("$.providers." + vendor.id()).value("CLOSED"));
        }
    }

    @Test
    void signedOutCallersGet401EvenWithAKey() throws Exception {
        mvc.perform(post("/api/v1/ai/key-check/groq").header("X-Meteor-Groq-Key", GROQ_KEY))
                .andExpect(status().isUnauthorized());
    }
}
