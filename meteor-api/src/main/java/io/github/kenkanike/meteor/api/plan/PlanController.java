package io.github.kenkanike.meteor.api.plan;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import io.github.kenkanike.meteor.core.jmeter.JmxFinding;
import io.github.kenkanike.meteor.core.jmeter.JmxReport;
import io.github.kenkanike.meteor.core.jmeter.JmxRejectedException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

/**
 * Saved load tests: Meteor plans and uploaded {@code .jmx} files.
 */
@RestController
@RequestMapping("/api/v1/plans")
public class PlanController {

    private final PlanService plans;

    public PlanController(PlanService plans) {
        this.plans = plans;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PlanView create(@AuthenticationPrincipal MeteorPrincipal me, @RequestBody JsonNode plan) {
        return PlanView.of(plans.create(me.userId(), plan.toString(), PlanSource.MANUAL));
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public PlanView update(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id,
                           @RequestHeader(HttpHeaders.IF_MATCH) int version, @RequestBody JsonNode plan) {
        return PlanView.of(plans.update(me.userId(), id, plan.toString(), version));
    }

    @GetMapping
    public List<PlanSummary> list(@AuthenticationPrincipal MeteorPrincipal me) {
        return plans.list(me.userId()).stream().map(PlanSummary::of).toList();
    }

    @GetMapping("/{id}")
    public PlanView get(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        return PlanView.of(plans.get(me.userId(), id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        plans.remove(me.userId(), id);
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImportView importJmx(@AuthenticationPrincipal MeteorPrincipal me,
                                @RequestParam("file") MultipartFile file,
                                @RequestParam(value = "name", required = false) String name) throws IOException {
        String xml = new String(file.getBytes(), StandardCharsets.UTF_8);
        String planName = name != null ? name : stripExtension(file.getOriginalFilename());
        PlanService.Imported imported = plans.importJmx(me.userId(), planName, xml);
        return new ImportView(PlanSummary.of(imported.plan()), Inspection.of(imported.report()));
    }

    @GetMapping("/{id}/inspection")
    public Inspection inspection(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        return Inspection.of(plans.inspect(me.userId(), id));
    }

    @GetMapping(path = "/{id}/export.jmx")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        StoredPlan plan = plans.get(me.userId(), id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(safeFileName(plan.getName()) + ".jmx").build().toString())
                .body(plans.exportJmx(me.userId(), id));
    }

    @ExceptionHandler(JmxRejectedException.class)
    ProblemDetail rejected(JmxRejectedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    private static String stripExtension(String fileName) {
        if (fileName == null) {
            return null;
        }
        return fileName.toLowerCase().endsWith(".jmx") ? fileName.substring(0, fileName.length() - 4) : fileName;
    }

    static String safeFileName(String name) {
        String cleaned = name.replaceAll("[^A-Za-z0-9._ -]", "").strip().replace(' ', '-');
        return cleaned.isEmpty() ? "meteor-plan" : cleaned;
    }

    public record PlanSummary(UUID id, String name, PlanSource source, int version, Instant updatedAt) {
        static PlanSummary of(StoredPlan p) {
            return new PlanSummary(p.getId(), p.getName(), p.getSource(), p.getVersion(), p.getUpdatedAt());
        }
    }

    public record PlanView(UUID id, String name, PlanSource source, int version, Instant updatedAt, String planJson) {
        static PlanView of(StoredPlan p) {
            return new PlanView(p.getId(), p.getName(), p.getSource(), p.getVersion(), p.getUpdatedAt(), p.getPlanJson());
        }
    }

    public record Inspection(Set<String> hosts, List<JmxFinding> findings, boolean runsScripts) {
        static Inspection of(JmxReport r) {
            return new Inspection(r.hosts(), r.findings(), r.runsScripts());
        }
    }

    public record ImportView(PlanSummary plan, Inspection inspection) {
    }
}
