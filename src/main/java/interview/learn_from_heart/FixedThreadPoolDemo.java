package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 写法 B：固定线程数的便捷工厂——代码短，但默认队列无界。
 * FixedThreadPoolDemo
 */
public class FixedThreadPoolDemo {
    public static void main(String[] args) throws Exception{
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for(int i = 0; i < 10; i++) {
                int value = i;
                futures.add(pool.submit(() -> value * value));
            }
            int sum = 0;
            for(Future<Integer> future: futures) {
                sum += future.get();
            }
            System.out.println(sum); // 285
            
        } finally {
            pool.shutdown();
            if(!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        }

        // Callable<Integer> task = () -> 100;

        // Integer result = task.call();
        // System.out.println(result);
    }
}
