package io.github.kenkanike.meteor.core.safety;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ErrorRateWatchTest {

    private final RunCaps caps = new RunCaps(10, 60, 50.0, 3);

    @Test
    void tripsOnlyAfterTheWholeWindowIsAboveTheLimit() {
        ErrorRateWatch watch = new ErrorRateWatch(caps);

        assertThat(watch.record(10, 6)).isFalse();
        assertThat(watch.record(10, 9)).isFalse();
        assertThat(watch.record(10, 10)).isTrue();
    }

    @Test
    void aHealthySecondResetsTheCount() {
        ErrorRateWatch watch = new ErrorRateWatch(caps);

        watch.record(10, 6);
        watch.record(10, 6);
        watch.record(10, 5);

        assertThat(watch.record(10, 6)).isFalse();
    }

    @Test
    void secondsWithoutRequestsChangeNothing() {
        ErrorRateWatch watch = new ErrorRateWatch(caps);

        watch.record(10, 10);
        watch.record(0, 0);
        watch.record(10, 10);

        assertThat(watch.tripped()).isFalse();
        assertThat(watch.record(10, 10)).isTrue();
    }

    @Test
    void rejectsImpossibleCounts() {
        ErrorRateWatch watch = new ErrorRateWatch(caps);

        assertThatThrownBy(() -> watch.record(5, 6)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> watch.record(-1, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void capsMustBeSensible() {
        assertThatThrownBy(() -> new RunCaps(0, 1, 50, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunCaps(1, 1, 0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunCaps(1, 1, 101, 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
