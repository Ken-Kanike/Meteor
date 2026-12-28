package io.github.kenkanike.meteor.api.web;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * In-memory token buckets that cap how fast one caller can use the api.
 *
 * <p>The hosted api runs as a single instance, so memory is enough. Idle buckets expire after an hour.
 */
@Component
public class RateLimits {

    /** Kinds of limits. */
    public enum Limit {
        /** Ordinary web api calls: 120 a minute. */
        API(() -> Bandwidth.builder().capacity(120).refillIntervally(120, Duration.ofMinutes(1)).build()),
        /** Ownership checks: 10 an hour, so Meteor isn't used to hammer DNS or other sites. */
        VERIFY(() -> Bandwidth.builder().capacity(10).refillIntervally(10, Duration.ofHours(1)).build()),
        /** Runner calls: 600 a minute, enough for long polls and once-a-second metrics. */
        RUNNER(() -> Bandwidth.builder().capacity(600).refillGreedy(600, Duration.ofMinutes(1)).build());

        private final Supplier<Bandwidth> bandwidth;

        Limit(Supplier<Bandwidth> bandwidth) {
            this.bandwidth = bandwidth;
        }
    }

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(1))
            .maximumSize(100_000)
            .build();

    /**
     * Takes one request from the caller's bucket.
     *
     * @param limit which limit applies
     * @param caller user id, runner id or hashed IP
     * @return seconds to wait, or 0 when the request may go ahead
     */
    public long tryConsume(Limit limit, String caller) {
        Bucket bucket = buckets.get(limit.name() + ":" + caller,
                key -> Bucket.builder().addLimit(limit.bandwidth.get()).build());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        return probe.isConsumed() ? 0 : Math.max(1, Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds());
    }
}
