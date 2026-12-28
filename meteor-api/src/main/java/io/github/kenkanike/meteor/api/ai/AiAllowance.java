package io.github.kenkanike.meteor.api.ai;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Daily AI allowance, per user and for the whole server, reset at midnight UTC.
 *
 * <p>The free AI tiers have daily quotas shared by every user of a hosted server. The server-wide cap keeps one
 * busy day from using all of it; the per-user cap keeps it fair. Answers served from the report cache are free.
 */
@Component
public class AiAllowance {

    private final int perUser;
    private final int total;
    private final Clock clock;
    private final Cache<String, AtomicInteger> used = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofDays(2)).maximumSize(100_000).build();

    public AiAllowance(AiProperties properties, @Value("${meteor.ai.daily-calls-total:200}") int total, Clock clock) {
        this.perUser = properties.dailyCallsPerUser();
        this.total = total;
        this.clock = clock;
    }

    /**
     * Uses one call from today's allowance.
     *
     * @param userId the caller
     * @throws AiLimitException when the user or the server has none left today
     */
    public void take(UUID userId) {
        String day = LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString();
        AtomicInteger server = used.get(day, d -> new AtomicInteger());
        AtomicInteger mine = used.get(day + "/" + userId, d -> new AtomicInteger());
        if (mine.get() >= perUser) {
            throw new AiLimitException("you've used today's " + perUser + " AI requests; they reset at midnight UTC");
        }
        if (server.incrementAndGet() > total) {
            server.decrementAndGet();
            throw new AiLimitException("this server has used today's AI allowance; it resets at midnight UTC");
        }
        mine.incrementAndGet();
    }

    /**
     * Calls the user has left today.
     *
     * @param userId the user
     * @return remaining calls
     */
    public int remaining(UUID userId) {
        String day = LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString();
        AtomicInteger mine = used.getIfPresent(day + "/" + userId);
        return Math.max(0, perUser - (mine == null ? 0 : mine.get()));
    }
}
