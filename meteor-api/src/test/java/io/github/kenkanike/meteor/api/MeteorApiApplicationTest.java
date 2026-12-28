package io.github.kenkanike.meteor.api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MeteorApiApplicationTest {

    @Test
    void contextLoads() {
    }
}
