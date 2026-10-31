package interview.slidingwindowratelimiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SlidingWindowRateLimiterTest {

    private AtomicLong clock;
    private SlidingWindowRateLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = new AtomicLong(0);

        // 每 1000 毫秒最多放行 2 个请求
        limiter = new SlidingWindowRateLimiter(
                2, 1000, clock::get);
    }

    @Test
    void shouldAllowRequestsBelowLimit() {
        assertTrue(limiter.allowRequest("alice"));
        assertTrue(limiter.allowRequest("alice"));
    }

    @Test
    void shouldRejectRequestWhenLimitReached() {
        assertTrue(limiter.allowRequest("alice"));
        assertTrue(limiter.allowRequest("alice"));

        assertFalse(limiter.allowRequest("alice"));
    }

    @Test
    void shouldAllowRequestAfterOldestRequestExpires() {
        assertTrue(limiter.allowRequest("alice")); // t = 0

        clock.set(TimeUnit.MILLISECONDS.toNanos(500));
        assertTrue(limiter.allowRequest("alice")); // t = 500

        // t = 1000：t=0 的请求恰好过期
        clock.set(TimeUnit.MILLISECONDS.toNanos(1000));
        assertTrue(limiter.allowRequest("alice"));

        // t=500 的请求仍在窗口内；此时窗口中有
        // t=500 和 t=1000 两条记录，不能再放行
        assertFalse(limiter.allowRequest("alice"));
    }

    @Test
    void shouldExpireRequestAtExactWindowBoundary() {
        SlidingWindowRateLimiter singleLimit =
                new SlidingWindowRateLimiter(
                        1, 1000, clock::get);

        assertTrue(singleLimit.allowRequest("alice"));

        clock.set(TimeUnit.MILLISECONDS.toNanos(999));
        assertFalse(singleLimit.allowRequest("alice"));

        // 恰好过去 1000ms，t=0 的请求过期
        clock.set(TimeUnit.MILLISECONDS.toNanos(1000));
        assertTrue(singleLimit.allowRequest("alice"));
    }

    @Test
    void rejectedRequestShouldNotConsumeAnotherSlot() {
        assertTrue(limiter.allowRequest("alice"));
        assertTrue(limiter.allowRequest("alice"));
        assertFalse(limiter.allowRequest("alice"));

        // 最早的记录过期后，应能放行一个请求
        clock.set(TimeUnit.MILLISECONDS.toNanos(1000));
        assertTrue(limiter.allowRequest("alice"));
    }

    @Test
    void shouldIsolateDifferentUsers() {
        assertTrue(limiter.allowRequest("alice"));
        assertTrue(limiter.allowRequest("alice"));
        assertFalse(limiter.allowRequest("alice"));

        // alice 达到限额，不影响 bob
        assertTrue(limiter.allowRequest("bob"));
        assertTrue(limiter.allowRequest("bob"));
        assertFalse(limiter.allowRequest("bob"));
    }

    @Test
    void shouldRejectInvalidConstructorArguments() {
        assertThrows(IllegalArgumentException.class,
                () -> new SlidingWindowRateLimiter(
                        0, 1000, clock::get));

        assertThrows(IllegalArgumentException.class,
                () -> new SlidingWindowRateLimiter(
                        10, 0, clock::get));

        assertThrows(IllegalArgumentException.class,
                () -> new SlidingWindowRateLimiter(
                        10, 1000, null));
    }

    @Test
    void shouldRejectInvalidUserIds() {
        assertThrows(IllegalArgumentException.class,
                () -> limiter.allowRequest(null));

        assertThrows(IllegalArgumentException.class,
                () -> limiter.allowRequest(""));

        assertThrows(IllegalArgumentException.class,
                () -> limiter.allowRequest("   "));
    }

    @Test
    void shouldNotExceedLimitUnderConcurrentRequests()
            throws InterruptedException {

        int threadCount = 100;
        int limit = 10;

        SlidingWindowRateLimiter concurrentLimiter =
                new SlidingWindowRateLimiter(
                        limit, 1000, clock::get);

        ExecutorService pool =
                Executors.newFixedThreadPool(threadCount);

        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger allowed = new AtomicInteger();

        try {
            for (int i = 0; i < threadCount; i++) {
                pool.submit(() -> {
                    ready.countDown();

                    try {
                        start.await();

                        if (concurrentLimiter.allowRequest("alice")) {
                            allowed.incrementAndGet();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            pool.shutdown();
            assertTrue(pool.awaitTermination(
                    10, TimeUnit.SECONDS));

            assertEquals(limit, allowed.get());
        } finally {
            pool.shutdownNow();
        }
    }
}
