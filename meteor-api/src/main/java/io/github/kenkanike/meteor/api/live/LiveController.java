package io.github.kenkanike.meteor.api.live;

import io.github.kenkanike.meteor.api.run.Run;
import io.github.kenkanike.meteor.api.run.RunService;
import io.github.kenkanike.meteor.api.security.MeteorPrincipal;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Live results for a run, as a server-sent event stream.
 *
 * <p>The stream opens with the run's current status. After that it carries {@code metrics} events with each
 * second's rows and {@code status} events, and it closes when the run ends.
 */
@RestController
public class LiveController {

    private final RunService runs;
    private final LiveResults live;

    public LiveController(RunService runs, LiveResults live) {
        this.runs = runs;
        this.live = live;
    }

    @GetMapping(path = "/api/v1/runs/{id}/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter live(@AuthenticationPrincipal MeteorPrincipal me, @PathVariable UUID id) throws IOException {
        Run run = runs.get(me.userId(), id);
        SseEmitter emitter = live.open(me.userId(), id);
        emitter.send(SseEmitter.event().name("status")
                .data(new LiveResults.StatusEvent(run.getStatus().name(), run.getStopReason()), MediaType.APPLICATION_JSON));
        if (!run.getStatus().isActive()) {
            emitter.complete();
        }
        return emitter;
    }
}
