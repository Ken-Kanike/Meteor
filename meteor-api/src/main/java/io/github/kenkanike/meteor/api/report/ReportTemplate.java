package io.github.kenkanike.meteor.api.report;

import io.github.kenkanike.meteor.core.analysis.RunAnalysis;

/**
 * The report used when AI is off or keeps quoting numbers it was not given. Plain, but always correct.
 */
final class ReportTemplate {

    private ReportTemplate() {
    }

    static String render(RunFacts facts) {
        RunAnalysis a = facts.analysis();
        RunAnalysis.Stats t = a.totals();
        StringBuilder md = new StringBuilder();
        md.append("## Summary\n\n");
        if (t.samples() == 0) {
            md.append("No requests were recorded for this run.\n");
            return md.toString();
        }
        md.append("The run sent ").append(t.samples()).append(" requests with up to ").append(facts.users())
                .append(" virtual users. The error rate was ").append(t.errorPercent()).append("% and p95 was ")
                .append(t.p95Ms()).append(" ms.");
        if (a.knee().isEmpty() && a.errorSpikes().isEmpty()) {
            md.append(" Response times stayed steady and no error spikes were found at this load.");
        }
        md.append("\n\n## What happened\n\n");
        md.append("- Busiest second: ").append(a.peakRequestsPerSecond()).append(" requests.\n");
        a.knee().ifPresent(k -> md.append("- Response times turned worse ").append(k.atSecond())
                .append(" seconds in, with about ").append(k.users()).append(" users: p95 went from ")
                .append(k.baselineP95Ms()).append(" ms to ").append(k.p95Ms()).append(" ms.\n"));
        a.errorSpikes().forEach(s -> md.append("- Errors reached ").append(s.peakErrorPercent())
                .append("% between second ").append(s.fromSecond()).append(" and ").append(s.toSecond())
                .append(", with about ").append(s.users()).append(" users.\n"));
        a.labels().stream().limit(5).forEach(s -> md.append("- ").append(s.label()).append(": ").append(s.samples())
                .append(" requests, p95 ").append(s.p95Ms()).append(" ms, ").append(s.errorPercent())
                .append("% errors.\n"));
        facts.criteria().forEach(c -> md.append("- Pass rule ").append(c.metric()).append(" at most ").append(c.max())
                .append(": ").append(c.passed() ? "met" : "missed").append(" (").append(c.actual()).append(").\n"));
        if (facts.stopReason() != null) {
            md.append("- The run ended early: ").append(facts.stopReason()).append(".\n");
        }
        md.append("\n## What to try\n\n");
        if (a.knee().isPresent()) {
            md.append("- Check connection pool and thread pool sizes on the service and its database.\n")
                    .append("- Look for slow queries in the busiest requests listed above.\n");
        }
        if (!a.errorSpikes().isEmpty()) {
            md.append("- Read the service's logs for the error stretch and look for timeouts.\n");
        }
        md.append("- Run again with a slower ramp-up to see the load where things change.\n");
        return md.toString();
    }
}
