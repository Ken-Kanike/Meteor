package io.github.kenkanike.meteor.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "demo.challenge=meteor-verify=demo-value")
@AutoConfigureMockMvc
class DemoTargetTest {

    @Autowired
    MockMvc mvc;

    @Test
    void servesProductsTheSpecAndTheOwnershipProof() throws Exception {
        mvc.perform(get("/products")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(50));
        mvc.perform(get("/products/3")).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Product 3"));
        mvc.perform(get("/products/99")).andExpect(status().isNotFound());
        mvc.perform(get("/openapi.yaml")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/checkout")));
        mvc.perform(get("/.well-known/meteor-challenge.txt"))
                .andExpect(content().string("meteor-verify=demo-value\n"));
    }

    @Test
    void slowsDownWhenMoreRequestsArriveThanThePoolHolds() throws Exception {
        SlowPool pool = new SlowPool(2, 50, 5_000);
        long alone = time(pool, 1);
        long crowded = time(pool, 8);

        assertThat(crowded).isGreaterThan(alone * 2);
    }

    private static long time(SlowPool pool, int concurrent) throws Exception {
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            long start = System.nanoTime();
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < concurrent; i++) {
                futures.add(exec.submit(() -> pool.query(() -> 1)));
            }
            for (Future<Integer> f : futures) {
                f.get();
            }
            return (System.nanoTime() - start) / 1_000_000;
        }
    }
}
