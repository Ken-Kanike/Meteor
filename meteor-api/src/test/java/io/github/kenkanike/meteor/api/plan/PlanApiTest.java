package io.github.kenkanike.meteor.api.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import io.github.kenkanike.meteor.api.user.AppUser;
import io.github.kenkanike.meteor.api.user.UserService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PlanApiTest {

    static final String PLAN = """
            {"name": "Checkout", "load": {"users": 50, "rampUpSeconds": 30, "holdSeconds": 120},
             "scenarios": [{"name": "Buy", "weight": 1, "steps": [
               {"name": "List", "method": "GET", "url": "https://shop.example.com/api/products"}]}]}
            """;

    static final String SCRIPTED_JMX = """
            <?xml version="1.0" encoding="UTF-8"?>
            <jmeterTestPlan version="1.2"><hashTree>
              <TestPlan testclass="TestPlan" testname="Legacy"/>
              <hashTree>
                <HTTPSamplerProxy testclass="HTTPSamplerProxy" testname="Home">
                  <stringProp name="HTTPSampler.domain">legacy.example.com</stringProp>
                </HTTPSamplerProxy><hashTree/>
                <JSR223Sampler testclass="JSR223Sampler" testname="Script"/><hashTree/>
              </hashTree>
            </hashTree></jmeterTestPlan>
            """;

    @Autowired
    MockMvc mvc;

    @Autowired
    UserService users;

    private MeteorPrincipal user(long githubId) {
        AppUser user = users.signIn(githubId, "p" + githubId, null);
        return new MeteorPrincipal(user.getId(), user.getLogin(), new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("OAUTH2_USER")), Map.of("login", user.getLogin()), "login"));
    }

    private String create(MeteorPrincipal me, String plan) throws Exception {
        String body = mvc.perform(post("/api/v1/plans").with(oauth2Login().oauth2User(me)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(plan))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    void createsReadsAndExportsAPlan() throws Exception {
        MeteorPrincipal me = user(5001);
        String id = create(me, PLAN);

        mvc.perform(get("/api/v1/plans/" + id).with(oauth2Login().oauth2User(me)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Checkout"))
                .andExpect(jsonPath("$.source").value("MANUAL"));

        byte[] jmx = mvc.perform(get("/api/v1/plans/" + id + "/export.jmx").with(oauth2Login().oauth2User(me)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"Checkout.jmx\""))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(jmx, StandardCharsets.UTF_8)).contains("jmeterTestPlan").contains("shop.example.com");
    }

    @Test
    void rejectsInvalidPlansWithAProblemDetail() throws Exception {
        mvc.perform(post("/api/v1/plans").with(oauth2Login().oauth2User(user(5002))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void updatesNeedTheCurrentVersion() throws Exception {
        MeteorPrincipal me = user(5003);
        String id = create(me, PLAN);
        String renamed = PLAN.replace("Checkout", "Checkout v2");

        mvc.perform(put("/api/v1/plans/" + id).with(oauth2Login().oauth2User(me)).with(csrf())
                        .header("If-Match", "0").contentType(MediaType.APPLICATION_JSON).content(renamed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Checkout v2"))
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(put("/api/v1/plans/" + id).with(oauth2Login().oauth2User(me)).with(csrf())
                        .header("If-Match", "0").contentType(MediaType.APPLICATION_JSON).content(renamed))
                .andExpect(status().isConflict());
    }

    @Test
    void importsAJmxFileAndReportsWhatItFound() throws Exception {
        MeteorPrincipal me = user(5004);
        MockMultipartFile file = new MockMultipartFile("file", "legacy.jmx", "application/xml",
                SCRIPTED_JMX.getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/v1/plans/import").file(file).with(oauth2Login().oauth2User(me)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plan.name").value("legacy"))
                .andExpect(jsonPath("$.plan.source").value("JMX"))
                .andExpect(jsonPath("$.inspection.hosts[0]").value("legacy.example.com"))
                .andExpect(jsonPath("$.inspection.runsScripts").value(true));
    }

    @Test
    void rejectsUnsafeJmxFiles() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "evil.jmx", "application/xml",
                "<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><jmeterTestPlan>&e;</jmeterTestPlan>"
                        .getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/v1/plans/import").file(file).with(oauth2Login().oauth2User(user(5005))).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void plansArePrivateToTheirOwner() throws Exception {
        String id = create(user(5006), PLAN);

        mvc.perform(get("/api/v1/plans/" + id).with(oauth2Login().oauth2User(user(5007))))
                .andExpect(status().isNotFound());
    }

    @Test
    void exportFileNamesAreSafe() {
        assertThat(PlanController.safeFileName("../../etc/passwd")).isEqualTo("....etcpasswd");
        assertThat(PlanController.safeFileName("My plan")).isEqualTo("My-plan");
        assertThat(PlanController.safeFileName("\"/\\")).isEqualTo("meteor-plan");
    }
}
