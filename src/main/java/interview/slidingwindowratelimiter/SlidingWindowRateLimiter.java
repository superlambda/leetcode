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

    private final ConcurrentHashMap<String, UserWindow> windows= new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(int limit, long windowMillis) {
        this(limit, windowMillis, System::nanoTime);
    }

    public SlidingWindowRateLimiter(int limit, long windowMillis, LongSupplier nanoTimeSupplier){
        if (limit <=0 || windowMillis <=0) {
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


    private class UserWindow{
        private Deque<Long> timestamps = new ArrayDeque<>();
        
        public synchronized boolean allow(){
            long now = nanoTimeSupplier.getAsLong();
            while(!timestamps.isEmpty() && now - timestamps.peekFirst() >= windowNanos) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= limit) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
        
    }
}
