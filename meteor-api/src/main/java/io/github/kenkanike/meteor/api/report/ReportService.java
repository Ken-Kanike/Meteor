package io.github.kenkanike.meteor.api.report;

import io.github.kenkanike.meteor.api.ai.AiAllowance;
import io.github.kenkanike.meteor.api.ai.AiGateway;
import io.github.kenkanike.meteor.api.ai.AiLimitException;
import io.github.kenkanike.meteor.api.ai.AiUnavailableException;
import io.github.kenkanike.meteor.api.metric.RunMetricStore;
import io.github.kenkanike.meteor.api.plan.PlanService;
import io.github.kenkanike.meteor.api.plan.StoredPlan;
import io.github.kenkanike.meteor.api.run.Run;
import io.github.kenkanike.meteor.api.run.RunService;
import io.github.kenkanike.meteor.api.web.NotFoundException;
import io.github.kenkanike.meteor.core.analysis.NumberCheck;
import io.github.kenkanike.meteor.core.analysis.RunAnalysis;
import io.github.kenkanike.meteor.core.manifest.ContentHash;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.PassCriterion;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes a plain-language report for a finished run.
 *
 * <p>The findings come from {@link RunAnalysis}; the AI only puts them into words and suggests what to try. If the
 * AI quotes a number that is not in the facts it gets one more try, and after that, when AI is off or when the
 * daily allowance is used up, a written
 * template is used instead. Reports are stored by the hash of their facts, so asking again costs nothing.
 */
@Service
public class ReportService {

    static final String PROMPT_VERSION = "run-report-v1";
    static final String TEMPLATE_MODEL = "meteor-template";

    static final String SYSTEM = """
            You explain load-test results to a developer who has never used JMeter.
            Write Markdown with these sections: "## Summary" (two or three sentences), "## What happened"
            (short bullets), "## Likely causes" and "## What to try" (three to five concrete fixes).
            Rules:
            - Use only numbers that appear in the facts. Do not calculate new ones or round them differently.
            - Response times are in milliseconds (ms); error rates are percentages.
            - Say "may" or "likely" for causes; the facts show symptoms, not proof.
            - A knee with few errors usually points to a saturated resource such as a connection pool, thread
              pool, CPU or a slow query. Error spikes under load often mean timeouts or exhausted resources.
            - If no knee and no error spikes were found, say the system held up at this load.
            - No greeting and no closing line.""";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RunService runs;
    private final PlanService plans;
    private final RunMetricStore metrics;
    private final AiReportRepository reports;
    private final AiGateway ai;
    private final AiAllowance allowance;
    private final Clock clock;

    public ReportService(RunService runs, PlanService plans, RunMetricStore metrics, AiReportRepository reports,
                         AiGateway ai, AiAllowance allowance, Clock clock) {
        this.runs = runs;
        this.plans = plans;
        this.metrics = metrics;
        this.reports = reports;
        this.ai = ai;
        this.allowance = allowance;
        this.clock = clock;
    }

    /**
     * Returns the run's report, writing it first if needed.
     *
     * @param userId owner
     * @param runId a finished run
     * @return the report
     */
    @Transactional
    public AiReport report(UUID userId, UUID runId) {
        Run run = runs.get(userId, runId);
        if (run.getStatus().isActive()) {
            throw new IllegalStateException("the run is still going; ask for the report when it ends");
        }
        RunFacts facts = facts(userId, run);
        String factsJson = JSON.writeValueAsString(facts);
        // The run id is part of the key: two runs with the same numbers still get their own reports.
        String hash = ContentHash.of(PROMPT_VERSION + "\n" + runId + "\n" + factsJson);
        return reports.findFirstByKindAndInputHashOrderByCreatedAtDesc(AiReport.Kind.RUN_REPORT, hash)
                // A plain template report is written again once the person brings an AI key.
                .filter(stored -> !TEMPLATE_MODEL.equals(stored.getModel()) || !ai.available(userId))
                .orElseGet(() -> reports.save(write(userId, run, facts, factsJson, hash)));
    }

    /**
     * The newest report for a run, if one was written.
     *
     * @param userId owner
     * @param runId the run
     * @return the report
     */
    @Transactional(readOnly = true)
    public AiReport latest(UUID userId, UUID runId) {
        runs.get(userId, runId);
        return reports.findFirstByRunIdAndKindOrderByCreatedAtDesc(runId, AiReport.Kind.RUN_REPORT)
                .orElseThrow(() -> new NotFoundException("report"));
    }

    RunFacts facts(UUID userId, Run run) {
        LoadProfile load = new LoadProfile(run.getUsers(), run.getRampUpSeconds(), run.getHoldSeconds());
        RunAnalysis analysis = RunAnalysis.of(metrics.find(run.getId(), null), load);
        return new RunFacts(run.getStatus().name(), run.getStopReason(), run.getUsers(), run.getRampUpSeconds(),
                run.getHoldSeconds(), analysis, criteria(userId, run, analysis));
    }

    private List<RunFacts.CriterionResult> criteria(UUID userId, Run run, RunAnalysis analysis) {
        StoredPlan plan;
        try {
            plan = plans.get(userId, run.getPlanId());
        } catch (NotFoundException e) {
            return List.of();
        }
        if (plan.getPlanJson() == null) {
            return List.of();
        }
        MeteorPlan meteorPlan = PlanJson.read(plan.getPlanJson());
        if (meteorPlan.criteria() == null) {
            return List.of();
        }
        return meteorPlan.criteria().stream().map(c -> {
            double actual = switch (c.metric()) {
                case P95_MS -> analysis.totals().p95Ms();
                case P99_MS -> analysis.totals().p99Ms();
                case ERROR_RATE_PERCENT -> analysis.totals().errorPercent();
            };
            return new RunFacts.CriterionResult(c.metric(), c.max(), actual, actual <= c.max());
        }).toList();
    }

    private AiReport write(UUID userId, Run run, RunFacts facts, String factsJson, String hash) {
        Instant now = Instant.now(clock);
        if (ai.available(userId)) {
            try {
                String prompt = "Facts:\n" + factsJson;
                for (int attempt = 0; attempt < 2; attempt++) {
                    allowance.take(userId);
                    AiGateway.AiAnswer answer = ai.ask(userId, SYSTEM, prompt, false);
                    List<String> unknown = NumberCheck.unknownNumbers(answer.text(), facts.numbers());
                    if (unknown.isEmpty()) {
                        return new AiReport(run.getId(), null, AiReport.Kind.RUN_REPORT, answer.model(), hash,
                                factsJson, answer.text(), now);
                    }
                    prompt = "Facts:\n" + factsJson + "\n\nYour last report used numbers that are not in the facts: "
                            + String.join(", ", unknown) + ". Rewrite it using only numbers from the facts.";
                }
            } catch (AiUnavailableException | AiLimitException e) {
                // Fall through to the written template.
            }
        }
        return new AiReport(run.getId(), null, AiReport.Kind.RUN_REPORT, TEMPLATE_MODEL, hash, factsJson,
                ReportTemplate.render(facts), now);
    }
}
