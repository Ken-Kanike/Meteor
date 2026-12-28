package io.github.kenkanike.meteor.api.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RateLimitsTest {

    @Test
    void verifyLimitAllowsTenAnHourPerCaller() {
        RateLimits limits = new RateLimits();
        for (int i = 0; i < 10; i++) {
            assertThat(limits.tryConsume(RateLimits.Limit.VERIFY, "user:a")).isZero();
        }

        assertThat(limits.tryConsume(RateLimits.Limit.VERIFY, "user:a")).isPositive();
        assertThat(limits.tryConsume(RateLimits.Limit.VERIFY, "user:b")).isZero();
        assertThat(limits.tryConsume(RateLimits.Limit.API, "user:a")).isZero();
    }
}
