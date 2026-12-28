package io.github.kenkanike.meteor.api.live;

import io.github.kenkanike.meteor.api.metric.MetricsReceived;
import io.github.kenkanike.meteor.api.run.RunStatusChanged;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Pushes a run's results and status changes to the browsers watching it, as server-sent events.
 *
 * <p>Events go out only after the data is committed, so a browser never sees rows the database rolled back. A
 * heartbeat comment every 15 seconds keeps proxies from closing quiet streams.
 */
@Component
public class LiveResults {

    /** Most streams one user may hold open. */
    public static final int MAX_STREAMS_PER_USER = 5;
    static final Duration STREAM_TIMEOUT = Duration.ofMinutes(35);

    private final Map<UUID, List<Watcher>> byRun = new ConcurrentHashMap<>();

    private record Watcher(UUID userId, SseEmitter emitter) {
    }

    /**
     * Opens a stream for a run the caller owns.
     *
     * @param userId owner
     * @param runId the run
     * @return the emitter to return from the controller
     */
    public SseEmitter open(UUID userId, UUID runId) {
        long open = byRun.values().stream().flatMap(List::stream).filter(w -> w.userId().equals(userId)).count();
        if (open >= MAX_STREAMS_PER_USER) {
            throw new IllegalStateException("too many live views are open; close one and try again");
        }
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT.toMillis());
        Watcher watcher = new Watcher(userId, emitter);
        byRun.computeIfAbsent(runId, id -> new CopyOnWriteArrayList<>()).add(watcher);
        Runnable remove = () -> forget(runId, watcher);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        return emitter;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void on(MetricsReceived event) {
        send(event.runId(), "metrics", event.rows());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void on(RunStatusChanged event) {
        send(event.runId(), "status", new StatusEvent(event.status().name(), event.stopReason()));
        if (!event.status().isActive()) {
            List<Watcher> watchers = byRun.remove(event.runId());
            if (watchers != null) {
                watchers.forEach(w -> w.emitter().complete());
            }
        }
    }

    @Scheduled(fixedRate = 15_000)
    void heartbeat() {
        byRun.forEach((runId, watchers) -> watchers.forEach(w -> {
            try {
                w.emitter().send(SseEmitter.event().comment("keep-alive"));
            } catch (IOException | IllegalStateException e) {
                forget(runId, w);
            }
        }));
    }

    int watching(UUID runId) {
        return byRun.getOrDefault(runId, List.of()).size();
    }

    private void send(UUID runId, String name, Object data) {
        for (Watcher w : byRun.getOrDefault(runId, List.of())) {
            try {
                w.emitter().send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                forget(runId, w);
            }
        }
    }

    private void forget(UUID runId, Watcher watcher) {
        byRun.computeIfPresent(runId, (id, list) -> {
            list.remove(watcher);
            return list.isEmpty() ? null : list;
        });
    }

    /**
     * The payload of a {@code status} event.
     *
     * @param status new status
     * @param stopReason why it stopped, when it did
     */
    public record StatusEvent(String status, String stopReason) {
    }
}
