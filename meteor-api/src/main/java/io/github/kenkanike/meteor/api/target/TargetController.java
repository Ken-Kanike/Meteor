package io.github.kenkanike.meteor.api.target;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ownership checks for the hosts a user wants to test.
 */
@RestController
@RequestMapping("/api/v1/targets")
public class TargetController {

    private final TargetService targets;

    public TargetController(TargetService targets) {
        this.targets = targets;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ChallengeView start(@AuthenticationPrincipal MeteorPrincipal me, @Valid @RequestBody StartRequest request) {
        TargetService.NewChallenge started = targets.start(me.userId(), request.host(), request.method());
        Target target = started.target();
        String instructions = switch (target.getMethod()) {
            case DNS -> "Add a TXT record named " + DnsChallengeSource.RECORD_PREFIX + target.getHost()
                    + " with this value, then press Verify.";
            case FILE -> "Serve this value as plain text at https://" + target.getHost() + FileChallengeSource.PATH
                    + ", then press Verify.";
        };
        return new ChallengeView(TargetView.of(target), started.challenge(), instructions);
    }

    @PostMapping("/{id}/verify")
    public TargetView verify(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        return TargetView.of(targets.verify(me.userId(), id));
    }

    @GetMapping
    public List<TargetView> list(@AuthenticationPrincipal MeteorPrincipal me) {
        return targets.list(me.userId()).stream().map(TargetView::of).toList();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        targets.remove(me.userId(), id);
    }

    public record StartRequest(@NotBlank @Size(max = 253) String host, @NotNull VerificationMethod method) {
    }

    public record ChallengeView(TargetView target, String challenge, String instructions) {
    }

    public record TargetView(UUID id, String host, VerificationMethod method, TargetStatus status,
                             Instant verifiedAt, Instant expiresAt, Instant lastCheckedAt) {
        static TargetView of(Target t) {
            return new TargetView(t.getId(), t.getHost(), t.getMethod(), t.getStatus(),
                    t.getVerifiedAt(), t.getExpiresAt(), t.getLastCheckedAt());
        }
    }
}
