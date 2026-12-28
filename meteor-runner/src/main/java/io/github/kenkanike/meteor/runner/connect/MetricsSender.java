package io.github.kenkanike.meteor.runner.connect;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Forwards each second's rows to the api and tells the run to stop when the api asks.
 *
 * <p>If a send fails, the rows are kept and sent with the next second, so a short network blip loses nothing.
 */
public class MetricsSender implements Consumer<List<SecondMetrics>> {

    private static final int MAX_PENDING = 600;

    private final ApiClient api;
    private final UUID runId;
    private final List<SecondMetrics> pending = new ArrayList<>();
    private volatile Runnable stopRequested = () -> { };

    public MetricsSender(ApiClient api, UUID runId) {
        this.api = api;
        this.runId = runId;
    }

    public void onStopRequested(Runnable action) {
        this.stopRequested = action;
    }

    @Override
    public synchronized void accept(List<SecondMetrics> rows) {
        pending.addAll(rows);
        flush();
    }

    /**
     * Sends everything held so far.
     */
    public synchronized void flush() {
        if (pending.isEmpty()) {
            return;
        }
        try {
            boolean stop = api.sendMetrics(runId, List.copyOf(pending));
            pending.clear();
            if (stop) {
                stopRequested.run();
            }
        } catch (IOException e) {
            if (pending.size() > MAX_PENDING) {
                pending.subList(0, pending.size() - MAX_PENDING).clear();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
