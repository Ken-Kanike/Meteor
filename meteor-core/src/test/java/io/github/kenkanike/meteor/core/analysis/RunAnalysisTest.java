package io.github.kenkanike.meteor.core.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import io.github.kenkanike.meteor.core.plan.LoadProfile;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunAnalysisTest {

    private static SecondMetrics all(long second, long samples, long errors, long p95) {
        return new SecondMetrics(1_000 + second, SecondMetrics.ALL, samples, errors, p95 / 2, p95, p95, p95 + 10,
                p95 + 20, samples * 100);
    }

    @Test
    void findsTheKneeWhereResponseTimesDoubleAndStayHigh() {
        List<SecondMetrics> rows = new ArrayList<>();
        for (int s = 0; s < 120; s++) {
            long p95 = s < 70 ? 120 : 900;
            rows.add(all(s, 50 + s, 0, s == 30 ? 2_000 : p95));
        }

        RunAnalysis analysis = RunAnalysis.of(rows, new LoadProfile(200, 100, 20));

        assertThat(analysis.knee()).isPresent();
        RunAnalysis.Knee knee = analysis.knee().get();
        assertThat(knee.atSecond()).isBetween(68, 72);
        assertThat(knee.users()).isBetween(136, 144);
        assertThat(knee.baselineP95Ms()).isEqualTo(120);
        assertThat(knee.p95Ms()).isEqualTo(900);
    }

    @Test
    void reportsNoKneeForASteadyRunAndIgnoresOneSlowSecond() {
        List<SecondMetrics> rows = new ArrayList<>();
        for (int s = 0; s < 60; s++) {
            rows.add(all(s, 40, 0, s == 20 ? 5_000 : 150));
        }

        assertThat(RunAnalysis.of(rows, new LoadProfile(50, 0, 60)).knee()).isEmpty();
    }

    @Test
    void groupsHighErrorSecondsIntoSpikes() {
        List<SecondMetrics> rows = new ArrayList<>();
        for (int s = 0; s < 60; s++) {
            boolean bad = (s >= 20 && s <= 25) || s == 40;
            rows.add(all(s, 100, bad ? (s == 22 ? 40 : 10) : 0, 100));
        }

        RunAnalysis analysis = RunAnalysis.of(rows, new LoadProfile(100, 0, 60));

        assertThat(analysis.errorSpikes()).singleElement().satisfies(spike -> {
            assertThat(spike.fromSecond()).isEqualTo(20);
            assertThat(spike.toSecond()).isEqualTo(25);
            assertThat(spike.peakErrorPercent()).isEqualTo(40.0);
        });
    }

    @Test
    void weightsTotalsByTrafficAndRanksLabels() {
        List<SecondMetrics> rows = List.of(
                all(0, 10, 1, 100), all(1, 30, 0, 200),
                new SecondMetrics(1_000, "Home", 30, 0, 50, 90, 100, 120, 150, 0),
                new SecondMetrics(1_000, "Login", 10, 1, 70, 300, 400, 450, 500, 0));

        RunAnalysis analysis = RunAnalysis.of(rows, new LoadProfile(5, 0, 2));

        assertThat(analysis.totals().samples()).isEqualTo(40);
        assertThat(analysis.totals().errorPercent()).isEqualTo(2.5);
        assertThat(analysis.totals().p95Ms()).isEqualTo(175);
        assertThat(analysis.peakRequestsPerSecond()).isEqualTo(30);
        assertThat(analysis.labels()).extracting(RunAnalysis.Stats::label).containsExactly("Home", "Login");
    }

    @Test
    void handlesARunWithNoTraffic() {
        RunAnalysis analysis = RunAnalysis.of(List.of(), new LoadProfile(1, 0, 10));

        assertThat(analysis.seconds()).isZero();
        assertThat(analysis.knee()).isEmpty();
        assertThat(RunAnalysis.usersAt(new LoadProfile(100, 50, 10), 25)).isEqualTo(50);
    }
}
