package io.github.kenkanike.meteor.api.manifest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.core.manifest.ContentHash;
import io.github.kenkanike.meteor.core.manifest.Ed25519Keys;
import io.github.kenkanike.meteor.core.manifest.ManifestVerifier;
import io.github.kenkanike.meteor.core.manifest.RunManifest;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ManifestApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ManifestService manifests;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void manifestsVerifyWithThePublishedKey() throws Exception {
        UUID user = UUID.randomUUID();
        UUID plan = UUID.randomUUID();
        UUID run = UUID.randomUUID();
        jdbc.update("insert into app_user (id, clerk_user_id, login, created_at) values (?, ?, 'm', now())", user, "user_9101");
        jdbc.update("insert into test_plan (id, user_id, name, source, plan_json, version, created_at, updated_at) "
                + "values (?, ?, 'p', 'MANUAL', '{}', 0, now(), now())", plan, user);
        jdbc.update("insert into run (id, plan_id, user_id, status, users, ramp_up_seconds, hold_seconds, created_at) "
                + "values (?, ?, ?, 'CLAIMED', 1, 0, 1, now())", run, plan, user);

        String jws = manifests.issue(run, user, Set.of("shop.example.com"), RunCaps.HOSTED, "{\"plan\":1}");

        String keys = mvc.perform(get("/.well-known/meteor-keys")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String x = JsonPath.read(keys, "$.keys[0].x");
        assertThat((String) JsonPath.read(keys, "$.keys[0].crv")).isEqualTo("Ed25519");

        RunManifest manifest = new ManifestVerifier(Ed25519Keys.fromJwkX(x)).verify(jws, Instant.now());
        assertThat(manifest.hosts()).containsExactly("shop.example.com");
        assertThat(manifest.runId()).isEqualTo(run.toString());
        assertThat(manifest.contentSha256()).isEqualTo(ContentHash.of("{\"plan\":1}"));
        assertThat(jdbc.queryForObject("select hosts from run_manifest where run_id = ?", String.class, run))
                .isEqualTo("shop.example.com");
    }
}
