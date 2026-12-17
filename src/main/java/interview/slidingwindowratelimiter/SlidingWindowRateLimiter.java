package interview.slidingwindowratelimiter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

public class SlidingWindowRateLimiter {
    private final int limit;
    private final long windowNanos;
    private final LongSupplier nanoTimeSupplier;

    private final ConcurrentHashMap<String, UserWindow> windows = new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(int limit, long windowMillis) {
        this(limit, windowMillis, System::nanoTime);
    }

    public SlidingWindowRateLimiter(int limit, long windowMillis, LongSupplier nanoTimeSupplier) {
        if (limit <= 0 || windowMillis <= 0) {
            throw new IllegalArgumentException(
                    "limit and windowMillis must be positive");
        }
        if (nanoTimeSupplier == null) {
            throw new IllegalArgumentException(
                    "nanoTimeSupplier must not be null");
        }
        this.limit = limit;
        this.windowNanos = TimeUnit.MILLISECONDS.toNanos(windowMillis);
        this.nanoTimeSupplier = nanoTimeSupplier;
    }

    public boolean allowRequest(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId must not be blank");
        }
        UserWindow userWindow = windows.computeIfAbsent(userId, id -> new UserWindow());
        return userWindow.allow();
    }

    private class UserWindow {
        private Deque<Long> timestamps = new ArrayDeque<>();

        public synchronized boolean allow() {
            long now = nanoTimeSupplier.getAsLong();
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= windowNanos) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= limit) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }

    }

    public static void main(String[] args) throws InterruptedException {

        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(3, 2000);

        String userA = "user-A";
        String userB = "user-B";

        // Test 1: 同一个用户，前 3 次允许，第 4 次拒绝
        System.out.println("=== Test 1: Rate Limit ===");

        for (int i = 1; i <= 4; i++) {
            System.out.println(
                    "Request " + i + ": " +
                            limiter.allowRequest(userA));
        }

        // Test 2: 不同用户，限流计数相互独立
        System.out.println("\n=== Test 2: User Isolation ===");

        System.out.println("User B: " + limiter.allowRequest(userB));

        // Test 3: 等待窗口过期，再次请求
        System.out.println("\n=== Test 3: Window Expiration ===");

        Thread.sleep(2100);

        for (int i = 1; i <= 4; i++) {
            System.out.println(
                    "Request " + i + ": " +
                            limiter.allowRequest(userA));
        }
    }

}
