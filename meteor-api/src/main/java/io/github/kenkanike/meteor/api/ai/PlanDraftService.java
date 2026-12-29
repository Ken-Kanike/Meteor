package io.github.kenkanike.meteor.api.ai;

import io.github.kenkanike.meteor.core.openapi.OpenApiOutline;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import io.github.kenkanike.meteor.core.plan.MeteorPlan;
import io.github.kenkanike.meteor.core.plan.PlanJson;
import io.github.kenkanike.meteor.core.plan.PlanValidationException;
import io.github.kenkanike.meteor.core.redact.Redactor;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Drafts a Meteor plan from an OpenAPI spec.
 *
 * <p>The model only chooses journeys, steps and think times, as JSON. The load numbers come from the user and are
 * capped here, every URL must start with the chosen base URL, and the JSON is checked like any other plan. A draft
 * is returned for review and is never saved or run by this service.
 */
@Service
public class PlanDraftService {

    static final String SYSTEM = """
            You write load-test plans for Meteor as a single JSON object and nothing else.
            Shape:
            {"name": string, "scenarios": [{"name": string, "weight": 1-100, "steps": [
              {"name": string, "method": "GET"|"POST"|"PUT"|"PATCH"|"DELETE", "url": absolute URL,
               "headers": {string: string}, "body": string or null, "thinkTimeMs": 0-60000}]}],
             "criteria": [{"metric": "P95_MS"|"P99_MS"|"ERROR_RATE_PERCENT", "max": number}]}
            Rules:
            - Use only operations listed in the outline. Never invent paths or hosts.
            - Every url starts with the base URL given. Fill path parameters with plausible sample values.
            - Prefer read operations. Use writes only when the goal asks for them.
            - Never put credentials, tokens or cookies in headers; leave authentication out.
            - Two to four scenarios that mirror real user journeys, weights adding up to 100.
            - Think times between 500 and 3000 ms unless the goal says otherwise.
            - Add sensible pass rules, such as P95_MS 800 and ERROR_RATE_PERCENT 1.
            Do not add a "load" field; it is set separately.""";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AiGateway ai;
    private final AiAllowance allowance;

    public PlanDraftService(AiGateway ai, AiAllowance allowance) {
        this.ai = ai;
        this.allowance = allowance;
    }

    /**
     * Drafts a plan.
     *
     * @param userId the caller, charged one AI call per attempt
     * @param request what to test
     * @return the checked draft
     */
    public Draft draft(UUID userId, DraftRequest request) {
        OpenApiOutline outline = OpenApiOutline.parse(request.spec());
        String baseUrl = baseUrl(request, outline);
        LoadProfile load = load(request);
        String outlineText = Redactor.redact(outline.toPromptText());
        String goal = Redactor.redact(request.goal() == null || request.goal().isBlank()
                ? "A typical day of traffic across the main user journeys." : request.goal().strip());
        String user = "Base URL: " + baseUrl + "\nGoal: " + cut(goal, 1000) + "\n\n" + outlineText;

        String feedback = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            String prompt = feedback == null ? user
                    : user + "\nYour previous answer was rejected: " + feedback + "\nReturn a corrected JSON object.";
            if (!ai.available(userId)) {
                throw new AiUnavailableException("add your own AI key in Settings to draft plans with AI");
            }
            allowance.take(userId);
            AiGateway.AiAnswer answer = ai.ask(userId, SYSTEM, prompt, true);
            try {
                MeteorPlan plan = PlanJson.read(complete(stripFences(answer.text()), load));
                checkUrls(plan, baseUrl);
                return new Draft(PlanJson.write(plan), notes(outline, plan), answer.provider(), answer.model());
            } catch (PlanValidationException | IllegalArgumentException e) {
                feedback = cut(e.getMessage(), 300);
            }
        }
        throw new IllegalArgumentException("the AI's plan broke a rule twice, so it was thrown away: " + feedback
                + ". Try again, or reword the goal");
    }

    private static String baseUrl(DraftRequest request, OpenApiOutline outline) {
        String chosen = request.baseUrl() != null && !request.baseUrl().isBlank() ? request.baseUrl().strip()
                : outline.servers().isEmpty() ? null : outline.servers().get(0);
        if (chosen == null) {
            throw new IllegalArgumentException("the spec lists no absolute server URL; enter the base URL to test");
        }
        URI uri = URI.create(chosen);
        if (!("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) || uri.getHost() == null) {
            throw new IllegalArgumentException("the base URL must start with http:// or https://");
        }
        return chosen.endsWith("/") ? chosen.substring(0, chosen.length() - 1) : chosen;
    }

    private static LoadProfile load(DraftRequest request) {
        RunCaps caps = RunCaps.HOSTED;
        int users = clamp(request.users() == null ? 50 : request.users(), 1, caps.maxUsers());
        int ramp = clamp(request.rampUpSeconds() == null ? 60 : request.rampUpSeconds(), 0, 600);
        int hold = clamp(request.holdSeconds() == null ? 300 : request.holdSeconds(), 10,
                caps.maxDurationSeconds() - ramp);
        return new LoadProfile(users, ramp, hold);
    }

    /**
     * Adds what the model was told to leave out, the load, before the plan is checked, and turns a request body
     * written as a JSON object into the text the plan format wants. A load the model wrote anyway is replaced.
     */
    private static String complete(String json, LoadProfile load) {
        JsonNode tree;
        try {
            tree = JSON.readTree(json);
        } catch (JacksonException e) {
            throw new PlanValidationException("plan JSON is not valid: " + e.getOriginalMessage());
        }
        if (!(tree instanceof ObjectNode plan)) {
            throw new PlanValidationException("the plan must be one JSON object");
        }
        plan.putObject("load").put("users", load.users()).put("rampUpSeconds", load.rampUpSeconds())
                .put("holdSeconds", load.holdSeconds());
        for (JsonNode scenario : plan.path("scenarios")) {
            for (JsonNode node : scenario.path("steps")) {
                if (node instanceof ObjectNode step && step.path("body").isContainer()) {
                    step.put("body", step.get("body").toString());
                }
            }
        }
        return plan.toString();
    }

    private static void checkUrls(MeteorPlan plan, String baseUrl) {
        String base = baseUrl.toLowerCase(Locale.ROOT);
        plan.scenarios().forEach(s -> s.steps().forEach(step -> {
            String url = step.url().toString().toLowerCase(Locale.ROOT);
            if (!(url.equals(base) || url.startsWith(base + "/") || url.startsWith(base + "?"))) {
                throw new IllegalArgumentException("step " + step.name() + " does not start with the base URL");
            }
        }));
    }

    private static List<String> notes(OpenApiOutline outline, MeteorPlan plan) {
        List<String> notes = new ArrayList<>();
        Set<String> hosts = new LinkedHashSet<>(plan.hosts());
        notes.add("Prove you own " + String.join(", ", hosts) + " before running this plan.");
        if (outline.truncated()) {
            notes.add("The spec is large, so only its first " + OpenApiOutline.MAX_OPERATIONS
                    + " operations were considered.");
        }
        boolean writes = plan.scenarios().stream().flatMap(s -> s.steps().stream())
                .anyMatch(step -> !"GET".equals(step.method().name()) && !"HEAD".equals(step.method().name()));
        if (writes) {
            notes.add("This plan changes data. Run it against a test environment, not production.");
        }
        notes.add("Add any authentication headers yourself; the AI never sees or writes them.");
        return notes;
    }

    static String stripFences(String text) {
        String t = text.strip();
        if (t.startsWith("```")) {
            t = t.replaceFirst("^```[a-zA-Z]*\\s*", "");
            int end = t.lastIndexOf("```");
            if (end >= 0) {
                t = t.substring(0, end);
            }
        }
        return t.strip();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    /**
     * What to draft.
     *
     * @param spec OpenAPI or Swagger document, JSON or YAML
     * @param baseUrl address to test; defaults to the spec's first server
     * @param goal what the test should show, in plain words
     * @param users peak virtual users, capped at 500
     * @param rampUpSeconds time to reach peak
     * @param holdSeconds time at peak
     */
    public record DraftRequest(String spec, String baseUrl, String goal, Integer users, Integer rampUpSeconds,
                               Integer holdSeconds) {
    }

    /**
     * A checked draft.
     *
     * @param plan plan JSON, ready to save
     * @param notes what to do before running it
     * @param provider which AI provider wrote it
     * @param model which model wrote it
     */
    public record Draft(String plan, List<String> notes, String provider, String model) {
    }
}
