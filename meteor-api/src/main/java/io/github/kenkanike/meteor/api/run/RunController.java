package io.github.kenkanike.meteor.api.run;

import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Starting, listing and stopping runs from the web app.
 */
@RestController
@RequestMapping("/api/v1/runs")
public class RunController {

    private final RunService runs;

    public RunController(RunService runs) {
        this.runs = runs;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RunView start(@AuthenticationPrincipal MeteorPrincipal me, @Valid @RequestBody StartRequest request) {
        return RunView.of(runs.start(me.userId(), request.planId(), request.runnerId()));
    }

    @GetMapping
    public List<RunView> recent(@AuthenticationPrincipal MeteorPrincipal me) {
        return runs.recent(me.userId()).stream().map(RunView::of).toList();
    }

    @GetMapping("/{id}")
    public RunView get(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        return RunView.of(runs.get(me.userId(), id));
    }

    @PostMapping("/{id}/stop")
    public RunView stop(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) {
        return RunView.of(runs.stop(me.userId(), id));
    }

    public record StartRequest(@NotNull UUID planId, UUID runnerId) {
    }

    public record RunView(UUID id, UUID planId, UUID runnerId, RunStatus status, int users, int rampUpSeconds,
                          int holdSeconds, String stopReason, Instant createdAt, Instant startedAt, Instant endedAt) {
        static RunView of(Run r) {
            return new RunView(r.getId(), r.getPlanId(), r.getRunnerId(), r.getStatus(), r.getUsers(),
                    r.getRampUpSeconds(), r.getHoldSeconds(), r.getStopReason(), r.getCreatedAt(),
                    r.getStartedAt(), r.getEndedAt());
        }
    }
}
