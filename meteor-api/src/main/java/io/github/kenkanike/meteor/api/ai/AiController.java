package io.github.kenkanike.meteor.api.ai;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI features for signed-in users.
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiGateway ai;
    private final AiAllowance allowance;
    private final PlanDraftService drafts;

    public AiController(AiGateway ai, AiAllowance allowance, PlanDraftService drafts) {
        this.ai = ai;
        this.allowance = allowance;
        this.drafts = drafts;
    }

    @GetMapping("/status")
    public Status status(@AuthenticationPrincipal MeteorPrincipal me) {
        return new Status(ai.available(me.userId()), allowance.remaining(me.userId()), ai.states(me.userId()));
    }

    /**
     * Drafts a plan from an OpenAPI spec. The draft is not saved.
     *
     * @param me the signed-in user
     * @param request spec, base URL, goal and load
     * @return the draft and notes
     */
    @PostMapping("/plan-drafts")
    public PlanDraftService.Draft draft(@AuthenticationPrincipal MeteorPrincipal me,
                                        @RequestBody PlanDraftService.DraftRequest request) {
        return drafts.draft(me.userId(), request);
    }

    /**
     * Tries the key sent with this request with one tiny call, so the settings page can say whether it works. The key
     * comes in the provider's header, as on any AI request, and is not kept.
     *
     * @param provider short name, such as groq
     * @param request the request carrying the key
     * @return whether the provider answered
     */
    @PostMapping("/key-check/{provider}")
    public KeyCheck check(@PathVariable String provider, jakarta.servlet.http.HttpServletRequest request) {
        String name = provider.strip().toLowerCase(java.util.Locale.ROOT);
        if (!ai.providerNames().contains(name)) {
            throw new IllegalArgumentException("unknown AI provider; use one of " + ai.providerNames());
        }
        String key = RequestAiKeys.read(request).get(name);
        if (key == null) {
            return new KeyCheck(false, "no " + name + " key came with the request");
        }
        return ai.check(name, key).map(reason -> new KeyCheck(false, reason)).orElseGet(() -> new KeyCheck(true, null));
    }

    /**
     * Whether a key worked.
     *
     * @param ok true when the provider answered
     * @param reason why not, or null
     */
    public record KeyCheck(boolean ok, String reason) {
    }

    /**
     * Whether AI features work right now.
     *
     * @param available whether this request carried a key for at least one provider
     * @param remainingToday the caller's AI requests left today
     * @param providers each provider's state for the caller: NO_KEY, or its circuit state
     */
    public record Status(boolean available, int remainingToday, java.util.Map<String, String> providers) {
    }
}
