package io.github.kenkanike.meteor.api.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiDocsTest {

    @Autowired
    MockMvc mvc;

    @Test
    void publishesTheWebAndRunnerContracts() throws Exception {
        String web = mvc.perform(get("/v3/api-docs/web"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Meteor API"))
                .andExpect(jsonPath("$.paths['/api/v1/plans']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/targets/{id}/verify']").exists())
                .andReturn().getResponse().getContentAsString();
        String runner = mvc.perform(get("/v3/api-docs/runner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/runner/whoami']").exists())
                .andReturn().getResponse().getContentAsString();

        assertThat(web).doesNotContain("/api/v1/runner/whoami");
        Path out = Path.of("target", "openapi");
        Files.createDirectories(out);
        Files.writeString(out.resolve("web.json"), web);
        Files.writeString(out.resolve("runner.json"), runner);
    }
}
