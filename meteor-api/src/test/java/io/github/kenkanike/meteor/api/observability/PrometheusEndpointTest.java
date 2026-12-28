package io.github.kenkanike.meteor.api.observability;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "management.endpoints.web.exposure.include=health,prometheus")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PrometheusEndpointTest {

    @Autowired
    MockMvc mvc;

    @Test
    void exposesHttpJvmAndMeteorMetricsWhenTurnedOn() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());

        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("jvm_memory_used_bytes")))
                .andExpect(content().string(Matchers.containsString("meteor_metric_rows_total")))
                .andExpect(content().string(Matchers.containsString("application=\"meteor-api\"")));
    }
}
