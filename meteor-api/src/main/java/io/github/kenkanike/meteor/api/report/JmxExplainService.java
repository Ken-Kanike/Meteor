package io.github.kenkanike.meteor.api.report;

import io.github.kenkanike.meteor.api.ai.AiAllowance;
import io.github.kenkanike.meteor.api.ai.AiGateway;
import io.github.kenkanike.meteor.api.ai.AiLimitException;
import io.github.kenkanike.meteor.api.ai.AiUnavailableException;
import io.github.kenkanike.meteor.api.plan.PlanService;
import io.github.kenkanike.meteor.api.plan.StoredPlan;
import io.github.kenkanike.meteor.core.jmeter.JmxFiles;
import io.github.kenkanike.meteor.core.jmeter.JmxFinding;
import io.github.kenkanike.meteor.core.jmeter.JmxOutline;
import io.github.kenkanike.meteor.core.jmeter.JmxReport;
import io.github.kenkanike.meteor.core.manifest.ContentHash;
import io.github.kenkanike.meteor.core.redact.Redactor;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Explains an uploaded {@code .jmx} file in plain words: what it does, the load it creates and what to watch for.
 *
 * <p>The AI sees a redacted outline of the file and the safety findings, never the raw XML.
 */
@Service
public class JmxExplainService {

    static final String PROMPT_VERSION = "jmx-explain-v1";

    static final String SYSTEM = """
            You explain Apache JMeter test files to a developer who has never used JMeter.
            Write Markdown with these sections: "## What this test does" (two or three sentences),
            "## Load it creates" (users, ramp-up, how long, think time), "## Requests" (short bullets) and
            "## Things to check" (scripts, hosts built from variables, missing assertions, very short think times).
            Use only what the outline shows; say when a value isn't set. No greeting and no closing line.""";

    private final PlanService plans;
    private final AiReportRepository reports;
    private final AiGateway ai;
    private final AiAllowance allowance;
    private final Clock clock;

    public JmxExplainService(PlanService plans, AiReportRepository reports, AiGateway ai, AiAllowance allowance, Clock clock) {
        this.plans = plans;
        this.reports = reports;
        this.ai = ai;
        this.allowance = allowance;
        this.clock = clock;
    }

    /**
     * Explains a saved {@code .jmx} plan, reusing an earlier explanation of the same content.
     *
     * @param userId owner
     * @param planId a plan imported from a {@code .jmx} file
     * @return the explanation
     */
    @Transactional
    public AiReport explain(UUID userId, UUID planId) {
        StoredPlan plan = plans.get(userId, planId);
        if (!plan.isJmx()) {
            throw new IllegalArgumentException("only plans imported from a .jmx file can be explained");
        }
        String outline = Redactor.redact(JmxOutline.of(plan.getJmxXml()));
        JmxReport report = JmxFiles.inspect(plan.getJmxXml());
        String facts = "Hosts: " + String.join(", ", report.hosts()) + "\nSafety findings:\n"
                + (report.findings().isEmpty() ? "- none\n" : report.findings().stream()
                .map(f -> "- " + f.kind() + " in " + f.element() + ": " + f.detail())
                .collect(Collectors.joining("\n", "", "\n")))
                + "Outline:\n" + outline;
        String hash = ContentHash.of(PROMPT_VERSION + "\n" + planId + "\n" + facts);
        return reports.findFirstByKindAndInputHashOrderByCreatedAtDesc(AiReport.Kind.JMX_EXPLANATION, hash)
                .filter(stored -> !ReportService.TEMPLATE_MODEL.equals(stored.getModel()) || !ai.available(userId))
                .orElseGet(() -> reports.save(write(userId, planId, facts, report, hash)));
    }

    private AiReport write(UUID userId, UUID planId, String facts, JmxReport report, String hash) {
        Instant now = Instant.now(clock);
        if (ai.available(userId)) {
            try {
                allowance.take(userId);
                AiGateway.AiAnswer answer = ai.ask(userId, SYSTEM, facts, false);
                return new AiReport(null, planId, AiReport.Kind.JMX_EXPLANATION, answer.model(), hash, facts,
                        answer.text(), now);
            } catch (AiUnavailableException | AiLimitException e) {
                // Fall through to the written summary.
            }
        }
        StringBuilder md = new StringBuilder("## What this test does\n\nIt sends requests to ")
                .append(report.hosts().isEmpty() ? "hosts set at run time" : String.join(", ", report.hosts()))
                .append(".\n\n## Things to check\n\n");
        if (report.findings().isEmpty()) {
            md.append("- No scripts or variable hosts were found.\n");
        }
        for (JmxFinding f : report.findings()) {
            md.append("- ").append(f.element()).append(": ").append(f.detail()).append('\n');
        }
        md.append("\n## Outline\n\n```\n").append(facts.substring(facts.indexOf("Outline:\n") + 9)).append("```\n");
        return new AiReport(null, planId, AiReport.Kind.JMX_EXPLANATION, ReportService.TEMPLATE_MODEL, hash, facts,
                md.toString(), now);
    }
}
