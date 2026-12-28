package io.github.kenkanike.meteor.runner.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;

class RunnerCommandTest {

    @TempDir
    Path dir;

    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    private final RunnerCommand command = new RunnerCommand(new PrintStream(buffer, true, StandardCharsets.UTF_8), "test");

    private String output() {
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private int run(String... args) {
        command.run(new DefaultApplicationArguments(args));
        return command.getExitCode();
    }

    private Path plan(String host, int users) throws IOException {
        Path file = dir.resolve("plan.json");
        Files.writeString(file, """
                {"name": "Smoke", "load": {"users": %d, "rampUpSeconds": 0, "holdSeconds": 1},
                 "scenarios": [{"name": "s", "weight": 1,
                   "steps": [{"name": "Home", "method": "GET", "url": "http://%s/"}]}]}
                """.formatted(users, host));
        return file;
    }

    @Test
    void printsUsageWithoutArguments() {
        assertThat(run()).isZero();
        assertThat(output()).contains("Usage:");
    }

    @Test
    void rejectsUnknownCommands() {
        assertThat(run("explode")).isEqualTo(OfflineRun.NOT_STARTED);
    }

    @Test
    void needsAPlanFile() {
        assertThat(run("run")).isEqualTo(OfflineRun.NOT_STARTED);
        assertThat(output()).contains("--plan=<file> is required");
    }

    @Test
    void refusesToRunUntilOwnershipIsConfirmed() throws IOException {
        Path file = plan("shop.example.com", 1);

        assertThat(run("run", "--plan=" + file)).isEqualTo(OfflineRun.NOT_STARTED);
        assertThat(output()).contains("This test sends load to: shop.example.com").contains("--confirm-ownership");
    }

    @Test
    void refusesPlansAboveTheCaps() throws IOException {
        Path file = plan("shop.example.com", 10_000);

        assertThat(run("run", "--plan=" + file, "--confirm-ownership")).isEqualTo(OfflineRun.NOT_STARTED);
        assertThat(output()).contains("above the limit");
    }

    @Test
    void reportsUnreadableFiles() {
        assertThat(run("run", "--plan=" + dir.resolve("missing.json"), "--confirm-ownership"))
                .isEqualTo(OfflineRun.NOT_STARTED);
        assertThat(output()).contains("Could not load");
    }
}
