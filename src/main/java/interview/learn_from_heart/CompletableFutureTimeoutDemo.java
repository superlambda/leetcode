package interview.learn_from_heart;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 写法 C：超时只完成 Future，不代表底层工作已经停止。
 * 
 * CompletableFutureTimeoutDemo
 */
public class CompletableFutureTimeoutDemo {
    public static void main(String[] args) throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        try {
            CompletableFuture<String> work = CompletableFuture.supplyAsync(() -> {
                started.countDown();
                ;
                try {
                    release.await();
                    return "late result";
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException();
                } finally {
                    finished.countDown();
                }
            }, pool);
            started.await();
            String result = work.orTimeout(30, TimeUnit.MILLISECONDS)
                    .exceptionally(error -> "fallback").join();
            System.out.println(result); // fallback
            System.out.println("still running=" + (finished.getCount() == 1)); // true
        } finally {
            release.countDown();
            pool.shutdown();
            if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        }
    }

}
