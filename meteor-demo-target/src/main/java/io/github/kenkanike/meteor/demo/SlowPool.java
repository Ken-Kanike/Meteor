package io.github.kenkanike.meteor.demo;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Stands in for a database connection pool: a fixed number of slots, each held for a short "query". Past that
 * many requests at once, callers wait in line, which is what makes response times bend upward under load.
 */
@Component
public class SlowPool {

    private final Semaphore slots;
    private final long queryMillis;
    private final long maxWaitMillis;

    public SlowPool(@Value("${demo.pool-size:8}") int size,
                    @Value("${demo.query-millis:40}") long queryMillis,
                    @Value("${demo.max-wait-millis:2000}") long maxWaitMillis) {
        this.slots = new Semaphore(size, true);
        this.queryMillis = queryMillis;
        this.maxWaitMillis = maxWaitMillis;
    }

    /**
     * Runs a "query" in a pool slot.
     *
     * @param work what to return
     * @return the result
     * @throws PoolTimeoutException when no slot frees up in time
     */
    public <T> T query(Supplier<T> work) {
        try {
            if (!slots.tryAcquire(maxWaitMillis, TimeUnit.MILLISECONDS)) {
                throw new PoolTimeoutException();
            }
            try {
                Thread.sleep(queryMillis);
                return work.get();
            } finally {
                slots.release();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PoolTimeoutException();
        }
    }

    public int waiting() {
        return slots.getQueueLength();
    }

    /** No pool slot freed up in time. */
    public static class PoolTimeoutException extends RuntimeException {
        public PoolTimeoutException() {
            super("timed out waiting for a database connection");
        }
    }
}
