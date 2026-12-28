package io.github.kenkanike.meteor.core.analysis;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Finds where a run started to struggle, using plain rules rather than AI.
 *
 * <p>The AI report is written from these facts, so the numbers in it come from here and can be checked.
 *
 * @param totals the whole run
 * @param labels each request label, busiest first
 * @param knee where response times turned sharply worse, if they did
 * @param errorSpikes stretches with a high error rate
 * @param peakRequestsPerSecond the busiest second
 * @param seconds seconds with traffic
 */
public record RunAnalysis(Stats totals, List<Stats> labels, Optional<Knee> knee, List<ErrorSpike> errorSpikes,
                          long peakRequestsPerSecond, int seconds) {

    static final int SMOOTHING_SECONDS = 5;
    static final int SUSTAINED_SECONDS = 5;
    static final double KNEE_FACTOR = 2.0;
    static final long KNEE_MIN_RISE_MS = 200;
    static final double SPIKE_ERROR_PERCENT = 5.0;
    static final int SPIKE_MIN_SECONDS = 3;

    /**
     * Totals for the run or one label.
     *
     * @param label request label, or ALL
     * @param samples requests sent
     * @param errors failed requests
     * @param errorPercent errors as a share of samples, to two decimals
     * @param p50Ms typical response time, weighted by traffic
     * @param p95Ms 95th percentile, weighted by traffic
     * @param p99Ms 99th percentile, weighted by traffic
     * @param maxMs slowest response
     */
    public record Stats(String label, long samples, long errors, double errorPercent, long p50Ms, long p95Ms,
                        long p99Ms, long maxMs) {
    }

    /**
     * Where response times turned worse.
     *
     * @param atSecond seconds after the first request
     * @param users virtual users at that time, from the load profile
     * @param baselineP95Ms p95 before the change
     * @param p95Ms p95 after the change, smoothed
     * @param requestsPerSecond throughput at that point
     */
    public record Knee(int atSecond, int users, long baselineP95Ms, long p95Ms, long requestsPerSecond) {
    }

    /**
     * A stretch with a high error rate.
     *
     * @param fromSecond start, seconds after the first request
     * @param toSecond end, inclusive
     * @param peakErrorPercent worst second's error rate, to one decimal
     * @param users virtual users at the start
     */
    public record ErrorSpike(int fromSecond, int toSecond, double peakErrorPercent, int users) {
    }

    /**
     * Analyses a run.
     *
     * @param rows every row of the run, any labels, any order
     * @param load the run's load profile
     * @return the analysis
     */
    public static RunAnalysis of(List<SecondMetrics> rows, LoadProfile load) {
        List<SecondMetrics> all = rows.stream().filter(r -> SecondMetrics.ALL.equals(r.label()))
                .filter(r -> r.samples() > 0)
                .sorted(Comparator.comparingLong(SecondMetrics::epochSecond)).toList();
        Map<String, List<SecondMetrics>> byLabel = rows.stream().filter(r -> !SecondMetrics.ALL.equals(r.label()))
                .collect(Collectors.groupingBy(SecondMetrics::label, LinkedHashMap::new, Collectors.toList()));
        List<Stats> labels = byLabel.entrySet().stream().map(e -> stats(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(Stats::samples).reversed()).toList();
        if (all.isEmpty()) {
            return new RunAnalysis(stats(SecondMetrics.ALL, List.of()), labels, Optional.empty(), List.of(), 0, 0);
        }
        long start = all.get(0).epochSecond();
        long peak = all.stream().mapToLong(SecondMetrics::samples).max().orElse(0);
        int seconds = (int) (all.get(all.size() - 1).epochSecond() - start + 1);
        return new RunAnalysis(stats(SecondMetrics.ALL, all), labels, knee(all, start, load),
                spikes(all, start, load), peak, seconds);
    }

    static Stats stats(String label, List<SecondMetrics> rows) {
        long samples = rows.stream().mapToLong(SecondMetrics::samples).sum();
        long errors = rows.stream().mapToLong(SecondMetrics::errors).sum();
        double errorPercent = samples == 0 ? 0 : Math.round(errors * 10_000.0 / samples) / 100.0;
        return new Stats(label, samples, errors, errorPercent, weighted(rows, SecondMetrics::p50Ms, samples),
                weighted(rows, SecondMetrics::p95Ms, samples), weighted(rows, SecondMetrics::p99Ms, samples),
                rows.stream().mapToLong(SecondMetrics::maxMs).max().orElse(0));
    }

    private static long weighted(List<SecondMetrics> rows, java.util.function.ToLongFunction<SecondMetrics> value,
                                 long samples) {
        if (samples == 0) {
            return 0;
        }
        double sum = 0;
        for (SecondMetrics r : rows) {
            sum += (double) value.applyAsLong(r) * r.samples();
        }
        return Math.round(sum / samples);
    }

    private static Optional<Knee> knee(List<SecondMetrics> all, long start, LoadProfile load) {
        if (all.size() < SUSTAINED_SECONDS * 3) {
            return Optional.empty();
        }
        long[] smooth = new long[all.size()];
        for (int i = 0; i < all.size(); i++) {
            List<Long> window = new ArrayList<>();
            for (int j = Math.max(0, i - SMOOTHING_SECONDS / 2); j <= Math.min(all.size() - 1, i + SMOOTHING_SECONDS / 2); j++) {
                window.add(all.get(j).p95Ms());
            }
            smooth[i] = median(window);
        }
        int baselineEnd = Math.max(SMOOTHING_SECONDS, all.size() / 5);
        List<Long> base = new ArrayList<>();
        for (int i = 0; i < baselineEnd; i++) {
            base.add(smooth[i]);
        }
        long baseline = Math.max(1, median(base));
        long threshold = Math.max(Math.round(baseline * KNEE_FACTOR), baseline + KNEE_MIN_RISE_MS);
        int run = 0;
        for (int i = baselineEnd; i < all.size(); i++) {
            run = smooth[i] > threshold ? run + 1 : 0;
            if (run == SUSTAINED_SECONDS) {
                int first = i - SUSTAINED_SECONDS + 1;
                int at = (int) (all.get(first).epochSecond() - start);
                return Optional.of(new Knee(at, usersAt(load, at), baseline, smooth[i], all.get(first).samples()));
            }
        }
        return Optional.empty();
    }

    private static List<ErrorSpike> spikes(List<SecondMetrics> all, long start, LoadProfile load) {
        List<ErrorSpike> spikes = new ArrayList<>();
        int from = -1;
        int last = -1;
        double worst = 0;
        for (SecondMetrics row : all) {
            int at = (int) (row.epochSecond() - start);
            boolean bad = row.samples() >= 5 && row.errorPercent() >= SPIKE_ERROR_PERCENT;
            if (bad) {
                if (from < 0 || at - last > 2) {
                    close(spikes, from, last, worst, load);
                    from = at;
                    worst = 0;
                }
                last = at;
                worst = Math.max(worst, row.errorPercent());
            }
        }
        close(spikes, from, last, worst, load);
        return List.copyOf(spikes);
    }

    private static void close(List<ErrorSpike> spikes, int from, int last, double worst, LoadProfile load) {
        if (from >= 0 && last - from + 1 >= SPIKE_MIN_SECONDS) {
            spikes.add(new ErrorSpike(from, last, Math.round(worst * 10) / 10.0, usersAt(load, from)));
        }
    }

    /**
     * Virtual users the load profile has running at a point in the run.
     *
     * @param load the profile
     * @param second seconds after the start
     * @return active users
     */
    public static int usersAt(LoadProfile load, int second) {
        if (load.rampUpSeconds() <= 0 || second >= load.rampUpSeconds()) {
            return load.users();
        }
        return Math.max(1, (int) Math.round((double) load.users() * second / load.rampUpSeconds()));
    }

    private static long median(List<Long> values) {
        List<Long> sorted = values.stream().sorted().toList();
        return sorted.get(sorted.size() / 2);
    }
}
