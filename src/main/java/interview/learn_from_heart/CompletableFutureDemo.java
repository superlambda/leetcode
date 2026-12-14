package interview.learn_from_heart;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CompletableFutureDemo {
    private static final ExecutorService pool = Executors.newFixedThreadPool(2);

    // 模拟异步调用 User Service
    public static CompletableFuture<String> getUserNameAsync(Integer userId) {
        return CompletableFuture.supplyAsync(() -> {
            System.out.println(
                    "Fetching username for userId=" + userId
                            + ", thread=" + Thread.currentThread().getName());

            // 模拟远程调用耗时
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }

            return "Alice";
        }, pool);
    }

    public static void main(String[] args) throws Exception {
        CompletableFuture<Integer> userId = CompletableFuture.completedFuture(100);

        CompletableFuture<CompletableFuture<String>> nested = userId.thenApply(id -> getUserNameAsync(id));

        System.out.println("Outer future completed: " + nested.isDone());

        CompletableFuture<String> inner = nested.join();

        System.out.println("Inner future completed: " + inner.isDone());
        // Either use join or get
        System.out.println("Username: " + inner.join());
        System.out.println("Username: " + inner.get());

        pool.shutdown();
    }
}
