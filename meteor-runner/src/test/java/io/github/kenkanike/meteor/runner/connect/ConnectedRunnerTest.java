package io.github.kenkanike.meteor.runner.connect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConnectedRunnerTest {

    @Test
    void runsAJobFromTheApiAndReportsItsResults() throws Exception {
        try (StubApi api = new StubApi()) {
            api.queue(api.job(UUID.randomUUID(), "PLAN", api.plan(2, 2), Set.of("127.0.0.1")));
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            ConnectedRunner runner = new ConnectedRunner(new ApiClient(api.base(), StubApi.TOKEN, "test"), false,
                    "test", new PrintStream(buffer, true, StandardCharsets.UTF_8), Clock.systemUTC());

            runner.run(1);

            assertThat(api.statuses).containsExactly("RUNNING", "FINISHED");
            assertThat(api.metricBatches.get()).isPositive();
            assertThat(api.targetHits.get()).isPositive();
            assertThat(buffer.toString(StandardCharsets.UTF_8)).contains("Finished run");
        }
    }

    @Test
    void reportsARefusedJobAsFailedWithoutSendingLoad() throws Exception {
        try (StubApi api = new StubApi()) {
            api.queue(api.job(UUID.randomUUID(), "PLAN", api.plan(2, 2), Set.of("example.com")));
            ConnectedRunner runner = new ConnectedRunner(new ApiClient(api.base(), StubApi.TOKEN, "test"), false,
                    "test", new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                    Clock.systemUTC());

            runner.run(1);

            assertThat(api.statuses).containsExactly("FAILED");
            assertThat(api.targetHits.get()).isZero();
        }
    }

    @Test
    void stopsWhenTheApiAsksItTo() throws Exception {
        try (StubApi api = new StubApi()) {
            api.queue(api.job(UUID.randomUUID(), "PLAN", api.plan(2, 30), Set.of("127.0.0.1")));
            ConnectedRunner runner = new ConnectedRunner(new ApiClient(api.base(), StubApi.TOKEN, "test"), false,
                    "test", new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                    Clock.systemUTC());
            Thread stopper = new Thread(() -> {
                try {
                    Thread.sleep(2_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                api.askToStop = true;
            });
            stopper.start();
            long started = System.nanoTime();

            runner.run(1);

            assertThat((System.nanoTime() - started) / 1_000_000_000L).isLessThan(20);
            assertThat(api.statuses).last().isEqualTo("FINISHED");
        }
    }

    @Test
    void waitsForAnApiThatIsStillWakingUp() throws Exception {
        try (StubApi api = new StubApi()) {
            api.asleepFor.set(2);
            api.queue(api.job(UUID.randomUUID(), "PLAN", api.plan(1, 1), Set.of("127.0.0.1")));
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            ConnectedRunner runner = new ConnectedRunner(new ApiClient(api.base(), StubApi.TOKEN, "test"), false,
                    "test", new PrintStream(buffer, true, StandardCharsets.UTF_8), Clock.systemUTC());
            runner.firstBackoff = Duration.ofMillis(20);

            runner.run(1);

            assertThat(api.statuses).containsExactly("RUNNING", "FINISHED");
            assertThat(buffer.toString(StandardCharsets.UTF_8)).contains("retrying").contains("Connected as runner");
        }
    }

    @Test
    void givesUpWhenTheTokenIsRefused() throws Exception {
        try (StubApi api = new StubApi()) {
            ConnectedRunner runner = new ConnectedRunner(new ApiClient(api.base(), "mtr_revoked", "test"), false,
                    "test", new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                    Clock.systemUTC());

            assertThatThrownBy(() -> runner.run(-1)).isInstanceOf(TokenRefusedException.class)
                    .hasMessageContaining("pair the runner again");
        }
    }

    @Test
    void refusesAPlainHttpApiAddressOutsideLocalhost() {
        assertThatThrownBy(() ->
                new ApiClient(java.net.URI.create("http://example.com"), StubApi.TOKEN, "test"))
                .hasMessageContaining("https");
    }
}
