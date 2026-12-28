package io.github.kenkanike.meteor.core.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class NumberCheckTest {

    private static final List<Number> FACTS = List.of(12_430, 2.35, 870, 140, 300, 1_800_000);

    @Test
    void acceptsNumbersFromTheFactsWithCommasAndRounding() {
        String report = """
                Your api handled 12,430 requests. The error rate was 2.4% and p95 rose from 140 ms to 870 ms
                once 300 users were active. The run lasted 30 minutes.
                1. Check the database pool.
                2. Add an index.""";

        assertThat(NumberCheck.unknownNumbers(report, FACTS)).isEmpty();
    }

    @Test
    void flagsInventedNumbers() {
        String report = "Latency peaked at 2300 ms with 450 users and 17.5% errors.";

        assertThat(NumberCheck.unknownNumbers(report, FACTS)).containsExactly("2300", "450", "17.5");
    }

    @Test
    void allowsSmallCountsAndPercentileNames() {
        assertThat(NumberCheck.unknownNumbers("Three fixes: try 2 workers, watch p99 and p50.", FACTS)).isEmpty();
        assertThat(NumberCheck.unknownNumbers("Upgrade to HTTP2 and use v3 of the driver.", FACTS)).isEmpty();
    }
}
