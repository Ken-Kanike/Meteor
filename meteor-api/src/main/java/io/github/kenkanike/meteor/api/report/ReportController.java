package io.github.kenkanike.meteor.api.report;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Plain-language reports for finished runs and explanations of uploaded .jmx files.
 */
@RestController
public class ReportController {

    private final ReportService reports;
    private final JmxExplainService explanations;

    public ReportController(ReportService reports, JmxExplainService explanations) {
        this.reports = reports;
        this.explanations = explanations;
    }

    @PostMapping("/api/v1/plans/{id}/explanation")
    public ReportView explain(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        return ReportView.of(explanations.explain(me.userId(), id));
    }

    @PostMapping("/api/v1/runs/{id}/report")
    public ReportView write(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        return ReportView.of(reports.report(me.userId(), id));
    }

    @GetMapping("/api/v1/runs/{id}/report")
    public ReportView latest(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        return ReportView.of(reports.latest(me.userId(), id));
    }

    /**
     * A report as the web app shows it.
     *
     * @param id report id
     * @param markdown the report
     * @param model which model wrote it, or meteor-template
     * @param facts the facts it was written from, as JSON
     * @param createdAt when it was written
     */
    public record ReportView(UUID id, String markdown, String model, String facts, Instant createdAt) {
        static ReportView of(AiReport r) {
            return new ReportView(r.getId(), r.getBodyMd(), r.getModel(), r.getFactsJson(), r.getCreatedAt());
        }
    }
}
