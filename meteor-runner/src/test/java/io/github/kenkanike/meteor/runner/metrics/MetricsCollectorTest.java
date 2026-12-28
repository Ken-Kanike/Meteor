package io.github.kenkanike.meteor.runner.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.jmeter.JmeterEnvironment;
import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.jmeter.samplers.SampleResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MetricsCollectorTest {

    private final List<List<SecondMetrics>> sent = new CopyOnWriteArrayList<>();
    private final AtomicLong now = new AtomicLong(10_000);
    private final MetricsCollector collector = new MetricsCollector(sent::add, now::get);

    @BeforeAll
    static void setUpJmeter() {
        JmeterEnvironment.ensureInitialized();
    }

    private static SampleResult result(String label, long endMillis, long elapsed, boolean ok) {
        SampleResult r = new SampleResult();
        r.setSampleLabel(label);
        r.setStampAndTime(endMillis - elapsed, elapsed);
        r.setSuccessful(ok);
        r.setBytes(100L);
        return r;
    }

    @Test
    void rollsResultsIntoOneRowPerLabelPerSecondPlusATotal() {
        for (int i = 1; i <= 100; i++) {
            collector.record(result("Login", 5_500, i, i % 10 != 0));
        }
        collector.record(result("Home", 5_900, 7, true));

        collector.flushAll();

        assertThat(sent).hasSize(1);
        List<SecondMetrics> rows = sent.get(0);
        assertThat(rows).extracting(SecondMetrics::label).containsExactly("Home", "Login", SecondMetrics.ALL);
        SecondMetrics login = rows.get(1);
        assertThat(login.epochSecond()).isEqualTo(5);
        assertThat(login.samples()).isEqualTo(100);
        assertThat(login.errors()).isEqualTo(10);
        assertThat(login.p50Ms()).isEqualTo(50);
        assertThat(login.p95Ms()).isEqualTo(95);
        assertThat(login.p99Ms()).isEqualTo(99);
        assertThat(login.maxMs()).isEqualTo(100);
        assertThat(login.bytes()).isEqualTo(10_000);
        assertThat(rows.get(2).samples()).isEqualTo(101);
    }

    @Test
    void sendsOnlySecondsThatAreCompleteAndKeepsTheRest() {
        collector.record(result("a", 7_200, 5, true));
        collector.record(result("a", 8_300, 5, true));
        collector.record(result("a", 9_100, 5, true));
        now.set(9_500);

        collector.flushCompleted();

        assertThat(sent).extracting(rows -> rows.get(0).epochSecond()).containsExactly(7L);

        collector.flushAll();
        assertThat(sent).extracting(rows -> rows.get(0).epochSecond()).containsExactly(7L, 8L, 9L);
    }

    @Test
    void sendsNothingWhenNoRequestsFinished() {
        collector.flushAll();

        assertThat(sent).isEmpty();
    }
}
