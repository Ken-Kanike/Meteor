package io.github.kenkanike.meteor.runner.cli;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OfflineRunTest {

    @TempDir
    Path dir;

    @Test
    void runsAPlanPrintsATableAndChecksPassRules() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            Path file = dir.resolve("plan.json");
            Files.writeString(file, """
                    {"name": "Local", "load": {"users": 2, "rampUpSeconds": 0, "holdSeconds": 2},
                     "scenarios": [{"name": "s", "weight": 1, "steps": [
                       {"name": "Home", "method": "GET", "url": "http://127.0.0.1:%d/", "thinkTimeMs": 50}]}],
                     "criteria": [{"metric": "ERROR_RATE_PERCENT", "max": 0}]}
                    """.formatted(server.getAddress().getPort()));
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();

            int code = new OfflineRun(new PrintStream(buffer, true, StandardCharsets.UTF_8), "test")
                    .execute(new RunOptions(file, true, false));

            String output = buffer.toString(StandardCharsets.UTF_8);
            assertThat(code).isEqualTo(OfflineRun.PASSED);
            assertThat(output).contains("Home").contains("Total").contains("All pass rules met.");
        } finally {
            server.stop(0);
        }
    }
}
