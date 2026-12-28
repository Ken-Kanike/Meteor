package io.github.kenkanike.meteor.runner.engine;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import io.github.kenkanike.meteor.core.safety.ErrorRateWatch;
import io.github.kenkanike.meteor.core.safety.RunCaps;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Watches each second's totals and stops the run when the error rate stays above the cap.
 *
 * <p>Wrap the metrics sink with it, so every second passes through the watch before it goes anywhere else.
 */
public final class AutoStop implements Consumer<List<SecondMetrics>> {

    private final ErrorRateWatch watch;
    private final RunCaps caps;
    private final Consumer<List<SecondMetrics>> next;
    private volatile HeadlessRun run;
    private volatile boolean triggered;

    public AutoStop(RunCaps caps, Consumer<List<SecondMetrics>> next) {
        this.caps = caps;
        this.watch = new ErrorRateWatch(caps);
        this.next = next;
    }

    /**
     * Connects the run to stop. Call before the run starts.
     *
     * @param run the run
     */
    public void attach(HeadlessRun run) {
        this.run = run;
    }

    @Override
    public void accept(List<SecondMetrics> rows) {
        next.accept(rows);
        rows.stream()
                .filter(row -> row.label().equals(SecondMetrics.ALL))
                .findFirst()
                .ifPresent(total -> {
                    if (!triggered && watch.record(total.samples(), total.errors())) {
                        triggered = true;
                        HeadlessRun target = run;
                        if (target != null) {
                            target.stop(reason());
                        }
                    }
                });
    }

    /**
     * Whether the error rate cap stopped the run.
     *
     * @return true once triggered
     */
    public boolean triggered() {
        return triggered;
    }

    private String reason() {
        return String.format(Locale.ROOT, "stopped automatically: more than %.0f%% of requests failed for %d seconds",
                caps.autoStopErrorPercent(), caps.autoStopWindowSeconds());
    }
}
