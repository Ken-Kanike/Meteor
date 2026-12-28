package io.github.kenkanike.meteor.core.metrics;

import java.util.Collection;

/**
 * Rolled-up results for one request label during one second of a run.
 *
 * <p>The runner sends these to the api once a second; the api stores them and streams them to the browser.
 *
 * @param epochSecond the second, as Unix time
 * @param label request label, or {@link #ALL} for every request in that second
 * @param samples requests finished in that second
 * @param errors failed requests
 * @param p50Ms median response time, in milliseconds
 * @param p90Ms 90th percentile response time
 * @param p95Ms 95th percentile response time
 * @param p99Ms 99th percentile response time
 * @param maxMs slowest response
 * @param bytes bytes received
 */
public record SecondMetrics(long epochSecond, String label, long samples, long errors,
                            long p50Ms, long p90Ms, long p95Ms, long p99Ms, long maxMs, long bytes) {

    /** Label used for the row that covers every request in a second. */
    public static final String ALL = "ALL";

    public SecondMetrics {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be blank");
        }
        if (samples < 0 || errors < 0 || errors > samples) {
            throw new IllegalArgumentException("errors must be between 0 and samples");
        }
        if (p50Ms > p90Ms || p90Ms > p95Ms || p95Ms > p99Ms || p99Ms > maxMs) {
            throw new IllegalArgumentException("percentiles must not decrease");
        }
    }

    /**
     * Share of failed requests.
     *
     * @return errors as a percentage of samples, or 0 when there were none
     */
    public double errorPercent() {
        return samples == 0 ? 0 : errors * 100.0 / samples;
    }

    /**
     * Sums counts across rows of the same second. Percentiles can't be summed, so the result keeps the highest of each.
     *
     * @param epochSecond the second
     * @param rows rows for that second
     * @return a row labelled {@link #ALL}
     */
    public static SecondMetrics totalOf(long epochSecond, Collection<SecondMetrics> rows) {
        long samples = 0;
        long errors = 0;
        long bytes = 0;
        long p50 = 0;
        long p90 = 0;
        long p95 = 0;
        long p99 = 0;
        long max = 0;
        for (SecondMetrics row : rows) {
            samples += row.samples();
            errors += row.errors();
            bytes += row.bytes();
            p50 = Math.max(p50, row.p50Ms());
            p90 = Math.max(p90, row.p90Ms());
            p95 = Math.max(p95, row.p95Ms());
            p99 = Math.max(p99, row.p99Ms());
            max = Math.max(max, row.maxMs());
        }
        return new SecondMetrics(epochSecond, ALL, samples, errors, p50, p90, p95, p99, max, bytes);
    }
}
