package io.github.kenkanike.meteor.api.ai;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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
    private final PlanDraftService drafts;

    public AiController(AiGateway ai, PlanDraftService drafts) {
        this.ai = ai;
        this.drafts = drafts;
    }

    @GetMapping("/status")
    public Status status() {
        return new Status(ai.available());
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
        return drafts.draft(request);
    }

    public record Status(boolean available) {
    }
}
