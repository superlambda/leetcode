package interview.learn_from_heart;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * 写法 B：thenApply / thenCompose / thenCombine——映射、展开依赖与合并独立结果。
 * 
 * 这里用第二个异步任务模拟“依赖价格的异步折扣服务”；若只是纯算术 amount - 20，直接 thenApply 更合适，不要为展示异步而制造调度。
 * CompletableFutureGraphDemo
 */
public class CompletableFutureGraphDemo {
    public static void main(String[] args) {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<Integer> price = CompletableFuture.supplyAsync(() -> 100, pool);

            CompletableFuture<Integer> discounted = price
                .thenCompose(amount -> CompletableFuture.supplyAsync(() -> amount -20, pool));

            CompletableFuture<Integer> shipping = CompletableFuture.supplyAsync(() -> 5, pool);
            
            CompletableFuture<String> result = discounted
                .thenCombine(shipping, Integer::sum)
                .thenApply(total -> "total=" + total);
            System.out.println(result.join());
        } finally {
            pool.shutdown();
        }
    }
}
