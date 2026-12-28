package io.github.kenkanike.meteor.runner.metrics;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.HdrHistogram.Histogram;
import org.apache.jmeter.engine.util.NoThreadClone;
import org.apache.jmeter.samplers.SampleEvent;
import org.apache.jmeter.samplers.SampleListener;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.testelement.AbstractTestElement;
import org.apache.jmeter.testelement.TestStateListener;

/**
 * Collects every request result and rolls them up into one {@link SecondMetrics} row per label per second.
 *
 * <p>One shared instance serves all JMeter threads. Each completed second is handed to the sink with its per-label
 * rows followed by an {@link SecondMetrics#ALL} row. A second is complete once the clock has moved one full second
 * past it, so late results still land in the right row.
 */
public class MetricsCollector extends AbstractTestElement implements SampleListener, TestStateListener, NoThreadClone {

    private static final long MAX_TRACKED_MS = 3_600_000L;

    private final transient Consumer<List<SecondMetrics>> sink;
    private final transient LongSupplier clockMillis;
    private final transient Map<Long, Map<String, Bucket>> seconds = new ConcurrentHashMap<>();
    private transient ScheduledExecutorService flusher;

    public MetricsCollector(Consumer<List<SecondMetrics>> sink) {
        this(sink, System::currentTimeMillis);
    }

    MetricsCollector(Consumer<List<SecondMetrics>> sink, LongSupplier clockMillis) {
        this.sink = sink;
        this.clockMillis = clockMillis;
        setName("Meteor metrics");
    }

    @Override
    public void sampleOccurred(SampleEvent event) {
        record(event.getResult());
    }

    /**
     * Adds one request result to its second and label.
     *
     * @param result the JMeter result
     */
    void record(SampleResult result) {
        long second = result.getEndTime() / 1000;
        Bucket bucket = seconds.computeIfAbsent(second, s -> new ConcurrentHashMap<>())
                .computeIfAbsent(result.getSampleLabel(), l -> new Bucket());
        bucket.add(result.getTime(), !result.isSuccessful(), result.getBytesAsLong());
    }

    /**
     * Sends every second that is complete by now.
     */
    void flushCompleted() {
        long completeBefore = clockMillis.getAsLong() / 1000 - 1;
        new TreeMap<>(seconds).keySet().stream()
                .filter(second -> second < completeBefore)
                .forEach(this::emit);
    }

    /**
     * Sends every second still held, complete or not. Called when the test ends.
     */
    void flushAll() {
        new TreeMap<>(seconds).keySet().forEach(this::emit);
    }

    private void emit(long second) {
        Map<String, Bucket> labels = seconds.remove(second);
        if (labels == null || labels.isEmpty()) {
            return;
        }
        List<SecondMetrics> rows = new ArrayList<>();
        new TreeMap<>(labels).forEach((label, bucket) -> rows.add(bucket.toMetrics(second, label)));
        rows.add(SecondMetrics.totalOf(second, rows));
        sink.accept(List.copyOf(rows));
    }

    @Override
    public void testStarted() {
        flusher = Executors.newSingleThreadScheduledExecutor(r -> Thread.ofPlatform().daemon().name("meteor-metrics").unstarted(r));
        flusher.scheduleAtFixedRate(this::flushCompleted, 250, 250, TimeUnit.MILLISECONDS);
    }

    @Override
    public void testStarted(String host) {
        testStarted();
    }

    @Override
    public void testEnded() {
        if (flusher != null) {
            flusher.shutdownNow();
        }
        flushAll();
    }

    @Override
    public void testEnded(String host) {
        testEnded();
    }

    @Override
    public void sampleStarted(SampleEvent event) {
        // only finished samples are counted
    }

    @Override
    public void sampleStopped(SampleEvent event) {
        // only finished samples are counted
    }

    private static final class Bucket {
        private final Histogram histogram = new Histogram(1, MAX_TRACKED_MS, 3);
        private final LongAdder samples = new LongAdder();
        private final LongAdder errors = new LongAdder();
        private final LongAdder bytes = new LongAdder();

        void add(long elapsedMs, boolean failed, long receivedBytes) {
            synchronized (histogram) {
                histogram.recordValue(Math.clamp(elapsedMs, 1, MAX_TRACKED_MS));
            }
            samples.increment();
            if (failed) {
                errors.increment();
            }
            bytes.add(Math.max(0, receivedBytes));
        }

        SecondMetrics toMetrics(long second, String label) {
            synchronized (histogram) {
                return new SecondMetrics(second, label, samples.sum(), errors.sum(),
                        histogram.getValueAtPercentile(50), histogram.getValueAtPercentile(90),
                        histogram.getValueAtPercentile(95), histogram.getValueAtPercentile(99),
                        histogram.getMaxValue(), bytes.sum());
            }
        }
    }
}
