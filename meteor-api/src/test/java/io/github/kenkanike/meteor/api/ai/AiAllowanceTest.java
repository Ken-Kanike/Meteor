package io.github.kenkanike.meteor.api.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AiAllowanceTest {

    private static AiProperties perUser(int calls) {
        return new AiProperties(null, null, Duration.ofSeconds(5), calls);
    }

    @Test
    void limitsEachUserPerDayAndResetsAtMidnightUtc() {
        MutableClock clock = new MutableClock(Instant.parse("2027-01-10T23:59:00Z"));
        AiAllowance allowance = new AiAllowance(perUser(2), clock);
        UUID user = UUID.randomUUID();

        allowance.take(user);
        allowance.take(user);
        assertThat(allowance.remaining(user)).isZero();
        assertThatThrownBy(() -> allowance.take(user)).isInstanceOf(AiLimitException.class)
                .hasMessageContaining("today's 2 AI requests");

        clock.now = Instant.parse("2027-01-11T00:00:01Z");
        allowance.take(user);
        assertThat(allowance.remaining(user)).isEqualTo(1);
    }

    static final class MutableClock extends Clock {
        Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
