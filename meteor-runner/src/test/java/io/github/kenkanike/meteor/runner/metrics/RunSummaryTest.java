package io.github.kenkanike.meteor.runner.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import io.github.kenkanike.meteor.core.plan.PassCriterion;
import io.github.kenkanike.meteor.core.plan.PassCriterion.Metric;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunSummaryTest {

    private static List<SecondMetrics> second(long s, long samples, long errors, long p95) {
        SecondMetrics login = new SecondMetrics(s, "Login", samples, errors, 10, 20, p95, p95 + 10, p95 + 50, 0);
        return List.of(login, SecondMetrics.totalOf(s, List.of(login)));
    }

    @Test
    void addsCountsAndKeepsTheWorstSecond() {
        RunSummary summary = new RunSummary();
        summary.add(second(1, 100, 0, 80));
        summary.add(second(2, 100, 10, 300));

        RunSummary.Totals all = summary.totals(SecondMetrics.ALL);
        assertThat(all.samples()).isEqualTo(200);
        assertThat(all.errors()).isEqualTo(10);
        assertThat(all.errorPercent()).isEqualTo(5.0);
        assertThat(all.worstP95Ms()).isEqualTo(300);
        assertThat(all.maxMs()).isEqualTo(350);
    }

    @Test
    void checksPassRules() {
        RunSummary summary = new RunSummary();
        summary.add(second(1, 100, 10, 300));

        assertThat(summary.failedCriteria(List.of(new PassCriterion(Metric.P95_MS, 500)))).isEmpty();
        assertThat(summary.failedCriteria(List.of(
                new PassCriterion(Metric.P95_MS, 200),
                new PassCriterion(Metric.ERROR_RATE_PERCENT, 1))))
                .containsExactly("P95_MS was 300.0, above the limit of 200.0",
                        "ERROR_RATE_PERCENT was 10.0, above the limit of 1.0");
    }

    @Test
    void tablePutsTheTotalLast() {
        RunSummary summary = new RunSummary();
        summary.add(second(1, 100, 0, 80));

        String[] lines = summary.table().split("\n");
        assertThat(lines[0]).startsWith("Request");
        assertThat(lines[1]).startsWith("Login");
        assertThat(lines[2]).startsWith("Total");
    }
}
