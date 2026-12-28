package io.github.kenkanike.meteor.core.plan;

/**
 * A rule the run must meet to pass, such as "p95 under 800 ms".
 *
 * @param metric what is measured
 * @param max highest acceptable value, in the metric's unit
 */
public record PassCriterion(Metric metric, double max) {

    /** Metrics a pass criterion can check. */
    public enum Metric {
        /** 95th percentile response time, in milliseconds. */
        P95_MS,
        /** 99th percentile response time, in milliseconds. */
        P99_MS,
        /** Share of failed requests, in percent. */
        ERROR_RATE_PERCENT
    }

    public PassCriterion {
        if (metric == null) {
            throw new PlanValidationException("pass criterion needs a metric");
        }
        if (max < 0 || Double.isNaN(max)) {
            throw new PlanValidationException("pass criterion limit must not be negative");
        }
        if (metric == Metric.ERROR_RATE_PERCENT && max > 100) {
            throw new PlanValidationException("error rate limit must not exceed 100 percent");
        }
    }
}
