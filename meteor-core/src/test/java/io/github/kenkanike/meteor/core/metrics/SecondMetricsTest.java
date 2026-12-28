package io.github.kenkanike.meteor.core.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class SecondMetricsTest {

    @Test
    void errorPercentHandlesEmptySeconds() {
        assertThat(new SecondMetrics(1, "a", 0, 0, 0, 0, 0, 0, 0, 0).errorPercent()).isZero();
        assertThat(new SecondMetrics(1, "a", 8, 2, 1, 2, 3, 4, 5, 0).errorPercent()).isEqualTo(25.0);
    }

    @Test
    void totalSumsCountsAndKeepsTheWorstPercentiles() {
        SecondMetrics a = new SecondMetrics(5, "a", 10, 1, 10, 20, 30, 40, 50, 100);
        SecondMetrics b = new SecondMetrics(5, "b", 5, 4, 15, 18, 35, 38, 90, 50);

        SecondMetrics total = SecondMetrics.totalOf(5, List.of(a, b));

        assertThat(total).isEqualTo(new SecondMetrics(5, SecondMetrics.ALL, 15, 5, 15, 20, 35, 40, 90, 150));
    }

    @Test
    void rejectsImpossibleRows() {
        assertThatThrownBy(() -> new SecondMetrics(1, " ", 1, 0, 0, 0, 0, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SecondMetrics(1, "a", 1, 2, 0, 0, 0, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SecondMetrics(1, "a", 1, 0, 9, 1, 1, 1, 1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
