package io.github.kenkanike.meteor.api.report;

import io.github.kenkanike.meteor.core.analysis.RunAnalysis;
import io.github.kenkanike.meteor.core.plan.PassCriterion;
import java.util.ArrayList;
import java.util.List;

/**
 * Everything a run report may say, in one place. The AI sees exactly this, and its numbers are checked against it.
 *
 * @param status how the run ended
 * @param stopReason why it ended early, if it did
 * @param users peak virtual users
 * @param rampUpSeconds time to reach the peak
 * @param holdSeconds time at the peak
 * @param analysis rule-based findings
 * @param criteria pass rules and whether each held
 */
public record RunFacts(String status, String stopReason, int users, int rampUpSeconds, int holdSeconds,
                       RunAnalysis analysis, List<CriterionResult> criteria) {

    /**
     * One pass rule.
     *
     * @param metric what it measures
     * @param max the limit
     * @param actual the run's value
     * @param passed whether the run stayed within it
     */
    public record CriterionResult(PassCriterion.Metric metric, double max, double actual, boolean passed) {
    }

    /**
     * Every number the report may quote.
     *
     * @return numbers from the facts
     */
    public List<Number> numbers() {
        List<Number> out = new ArrayList<>(List.of(users, rampUpSeconds, holdSeconds, rampUpSeconds + holdSeconds,
                analysis.peakRequestsPerSecond(), analysis.seconds()));
        addStats(out, analysis.totals());
        analysis.labels().stream().limit(10).forEach(s -> addStats(out, s));
        analysis.knee().ifPresent(k -> out.addAll(List.of(k.atSecond(), k.users(), k.baselineP95Ms(), k.p95Ms(),
                k.requestsPerSecond(), k.p95Ms() - k.baselineP95Ms())));
        analysis.errorSpikes().forEach(s -> out.addAll(List.of(s.fromSecond(), s.toSecond(), s.peakErrorPercent(),
                s.users(), s.toSecond() - s.fromSecond() + 1)));
        criteria.forEach(c -> out.addAll(List.of(c.max(), c.actual())));
        if (analysis.seconds() > 0) {
            out.add(Math.round((double) analysis.totals().samples() / analysis.seconds()));
        }
        return out;
    }

    private static void addStats(List<Number> out, RunAnalysis.Stats s) {
        out.addAll(List.of(s.samples(), s.errors(), s.errorPercent(), s.p50Ms(), s.p95Ms(), s.p99Ms(), s.maxMs(),
                s.samples() - s.errors()));
    }
}
