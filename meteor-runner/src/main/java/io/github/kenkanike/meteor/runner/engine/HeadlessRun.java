package io.github.kenkanike.meteor.runner.engine;

import io.github.kenkanike.meteor.core.jmeter.JmeterEnvironment;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.jmeter.engine.StandardJMeterEngine;
import org.apache.jorphan.collections.HashTree;

/**
 * Runs one JMeter test tree inside this JVM, with no JMeter install or GUI.
 *
 * <p>{@link #run()} blocks until the test ends on its own or {@link #stop(String)} is called from another thread.
 */
public final class HeadlessRun {

    private final HashTree tree;
    private final StandardJMeterEngine engine;
    private final AtomicBoolean started = new AtomicBoolean();
    private volatile String stopReason;

    public HeadlessRun(HashTree tree) {
        if (tree == null || tree.isEmpty()) {
            throw new IllegalArgumentException("test tree must not be empty");
        }
        this.tree = tree;
        // JMeter reads its properties into static fields when the engine class loads, so set them up first.
        JmeterEnvironment.ensureInitialized();
        this.engine = new StandardJMeterEngine();
    }

    /**
     * Runs the test and waits for it to finish.
     *
     * @return when it ran and why it ended
     */
    public RunOutcome run() {
        if (!started.compareAndSet(false, true)) {
            throw new IllegalStateException("a run can only be started once");
        }
        Instant start = Instant.now();
        engine.configure(tree);
        engine.run();
        Instant end = Instant.now();
        return new RunOutcome(start, end, stopReason);
    }

    /**
     * Asks the running test to stop. Threads finish their current request first.
     *
     * @param reason why the run is stopping, shown in results
     */
    public void stop(String reason) {
        stopReason = reason;
        engine.stopTest(true);
    }

    /**
     * When a run took place and why it ended.
     *
     * @param start start time
     * @param end end time
     * @param stopReason why the run was stopped early, or {@code null} when it finished normally
     */
    public record RunOutcome(Instant start, Instant end, String stopReason) {

        /**
         * Whether the run was stopped before its planned end.
         *
         * @return true when {@link HeadlessRun#stop(String)} ended it
         */
        public boolean stoppedEarly() {
            return stopReason != null;
        }

        /**
         * How long the run lasted.
         *
         * @return wall-clock duration
         */
        public Duration duration() {
            return Duration.between(start, end);
        }
    }
}
