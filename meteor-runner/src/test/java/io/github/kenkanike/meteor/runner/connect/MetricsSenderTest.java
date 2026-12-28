package io.github.kenkanike.meteor.runner.connect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class MetricsSenderTest {

    private static SecondMetrics row(long second) {
        return new SecondMetrics(second, SecondMetrics.ALL, 1, 0, 1, 1, 1, 1, 1, 1);
    }

    @Test
    void keepsRowsWhenASendFailsAndSendsThemWithTheNextSecond() {
        List<List<SecondMetrics>> sent = new ArrayList<>();
        AtomicBoolean fail = new AtomicBoolean(true);
        MetricsTransport flaky = (runId, rows) -> {
            if (fail.get()) {
                throw new IOException("offline");
            }
            sent.add(rows);
            return false;
        };
        MetricsSender sender = new MetricsSender(flaky, UUID.randomUUID());

        sender.accept(List.of(row(1)));
        fail.set(false);
        sender.accept(List.of(row(2)));

        assertThat(sent).singleElement().asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST).hasSize(2);
    }

    @Test
    void runsTheStopActionWhenTheTransportAsks() {
        AtomicBoolean stopped = new AtomicBoolean();
        MetricsSender sender = new MetricsSender((runId, rows) -> true, UUID.randomUUID());
        sender.onStopRequested(() -> stopped.set(true));

        sender.accept(List.of(row(1)));

        assertThat(stopped).isTrue();
    }
}
