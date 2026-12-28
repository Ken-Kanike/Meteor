package io.github.kenkanike.meteor.runner.metrics;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import io.github.kenkanike.meteor.core.plan.PassCriterion;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Totals for a whole run, built from the per-second rows.
 *
 * <p>Percentiles can't be added up across seconds, so the summary reports the worst second's p95 and p99, which is
 * the number that matters when asking "did it ever get slow?".
 */
public final class RunSummary {

    private final Map<String, Totals> byLabel = new TreeMap<>();

    /**
     * Adds one second's rows.
     *
     * @param rows rows from the collector
     */
    public synchronized void add(List<SecondMetrics> rows) {
        for (SecondMetrics row : rows) {
            byLabel.computeIfAbsent(row.label(), l -> new Totals()).add(row);
        }
    }

    /**
     * Totals for one label.
     *
     * @param label request label, or {@link SecondMetrics#ALL}
     * @return the totals, or empty totals when the label never ran
     */
    public synchronized Totals totals(String label) {
        return byLabel.getOrDefault(label, new Totals()).copy();
    }

    /**
     * Checks the run against the plan's pass rules, using the {@link SecondMetrics#ALL} totals.
     *
     * @param criteria pass rules
     * @return plain-language failures, empty when the run passed
     */
    public synchronized List<String> failedCriteria(List<PassCriterion> criteria) {
        Totals all = totals(SecondMetrics.ALL);
        List<String> failures = new ArrayList<>();
        for (PassCriterion criterion : criteria) {
            double actual = switch (criterion.metric()) {
                case P95_MS -> all.worstP95Ms;
                case P99_MS -> all.worstP99Ms;
                case ERROR_RATE_PERCENT -> all.errorPercent();
            };
            if (actual > criterion.max()) {
                failures.add(String.format(Locale.ROOT, "%s was %.1f, above the limit of %.1f",
                        criterion.metric(), actual, criterion.max()));
            }
        }
        return failures;
    }

    /**
     * Renders a plain-text table with one line per label and a total line.
     *
     * @return the table
     */
    public synchronized String table() {
        StringBuilder out = new StringBuilder();
        String format = "%-32s %10s %8s %10s %10s %10s%n";
        out.append(String.format(Locale.ROOT, format, "Request", "Count", "Errors", "Worst p95", "Worst p99", "Max"));
        byLabel.forEach((label, t) -> {
            if (!label.equals(SecondMetrics.ALL)) {
                out.append(row(format, label, t));
            }
        });
        Totals all = byLabel.get(SecondMetrics.ALL);
        if (all != null) {
            out.append(row(format, "Total", all));
        }
        return out.toString();
    }

    private static String row(String format, String label, Totals t) {
        String name = label.length() > 32 ? label.substring(0, 31) + "…" : label;
        return String.format(Locale.ROOT, format, name, t.samples,
                String.format(Locale.ROOT, "%.1f%%", t.errorPercent()),
                t.worstP95Ms + " ms", t.worstP99Ms + " ms", t.maxMs + " ms");
    }

    /** Totals for one label across the run. */
    public static final class Totals {
        private long samples;
        private long errors;
        private long worstP95Ms;
        private long worstP99Ms;
        private long maxMs;

        void add(SecondMetrics row) {
            samples += row.samples();
            errors += row.errors();
            worstP95Ms = Math.max(worstP95Ms, row.p95Ms());
            worstP99Ms = Math.max(worstP99Ms, row.p99Ms());
            maxMs = Math.max(maxMs, row.maxMs());
        }

        Totals copy() {
            Totals c = new Totals();
            c.samples = samples;
            c.errors = errors;
            c.worstP95Ms = worstP95Ms;
            c.worstP99Ms = worstP99Ms;
            c.maxMs = maxMs;
            return c;
        }

        public long samples() {
            return samples;
        }

        public long errors() {
            return errors;
        }

        public long worstP95Ms() {
            return worstP95Ms;
        }

        public long worstP99Ms() {
            return worstP99Ms;
        }

        public long maxMs() {
            return maxMs;
        }

        public double errorPercent() {
            return samples == 0 ? 0 : errors * 100.0 / samples;
        }
    }
}
