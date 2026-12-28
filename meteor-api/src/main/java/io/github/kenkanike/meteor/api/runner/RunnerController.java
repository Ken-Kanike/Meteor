package io.github.kenkanike.meteor.api.runner;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
 * Lets a signed-in user pair, list and revoke runners.
 */
@RestController
@RequestMapping("/api/v1/runners")
public class RunnerController {

    private final RunnerService runners;

    public RunnerController(RunnerService runners) {
        this.runners = runners;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PairedRunner pair(@AuthenticationPrincipal MeteorPrincipal me, @Valid @RequestBody PairRequest request) {
        RunnerService.Paired paired = runners.pair(me.userId(), request.name());
        return new PairedRunner(RunnerView.of(paired.runner()), paired.token());
    }

    @GetMapping
    public List<RunnerView> list(@AuthenticationPrincipal MeteorPrincipal me) {
        return runners.list(me.userId()).stream().map(RunnerView::of).toList();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        runners.revoke(me.userId(), id);
    }

    public record PairRequest(@NotBlank @Size(max = 100) String name) {
    }

    public record PairedRunner(RunnerView runner, String token) {
    }

    public record RunnerView(UUID id, String name, String version, Instant lastSeenAt, boolean active) {
        static RunnerView of(Runner r) {
            return new RunnerView(r.getId(), r.getName(), r.getVersion(), r.getLastSeenAt(), r.isActive());
        }
    }
}
