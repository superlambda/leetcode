package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 *  并发计数器练习：ConcurrentHashMap 原子更新
    练习目标： 使用 ConcurrentHashMap 实现一个线程安全的计数器，验证 compute() 在多线程并发更新场景下的原子性。

    需求：
    1. 创建一个 ConcurrentHashMap<String, Integer>，用于存储计数器。
    2. 创建一个包含 10 个工作线程的固定大小线程池。
    3. 每个线程对 Key "login" 累加 1000 次。
    4. 使用 CountDownLatch 控制任务启动，确保所有任务提交后统一开始执行。
    5. 使用 compute() 实现原子递增，避免并发更新导致的 Lost Update。
    6. 使用 Future.get() 等待所有任务完成。
    7. 正确关闭线程池，处理超时和线程中断。
    8. 最终验证计数结果。
    预期结果：
    login = 10000


    核心考察点：
    - ConcurrentHashMap.compute() 的原子更新语义。
    - Lost Update（丢失更新）问题。
    - ThreadPoolExecutor 的任务提交与生命周期管理。
    - CountDownLatch 的并发协调。
    - Future.get() 的任务完成等待与异常传播。
    扩展练习： 将 compute() 替换为 merge()，实现相同的并发计数功能。
 * ConcurrentMapDemo
 */
public class ConcurrentMapDemo {
    public static void main(String[] args) throws Exception {
        Map<String, Integer> counts = new ConcurrentHashMap<>();

        // // 1. Initialize login using putIfAbsent
        // counts.putIfAbsent("login", 1);

        // // 2. Initialize payment using computeIfAbsent
        // counts.computeIfAbsent("payment", key -> 1);

        // // 3. Increment login using compute
        // counts.compute("login", (key, oldValue) -> oldValue == null ? 1 : oldValue +
        // 1);

        // // 4. Increment payment using merge
        // counts.merge("payment", 1, Integer::sum);

        // // 5. Print results
        // System.out.println("login = " + counts.get("login"));
        // System.out.println("payment = " + counts.get("payment"));

        // login = 2
        // payment = 2
        CountDownLatch startGate = new CountDownLatch(1);
        Callable<Void> task = () -> {
            try {
                startGate.await();
                for (int i = 0; i < 1_000; i++) {
                    // counts.compute("login", (key, oldValue) -> oldValue == null ? 1 : oldValue + 1);
                    counts.merge("login", 1, Integer::sum);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        };

        List<Future<Void>> futures = new ArrayList<>();

        ThreadPoolExecutor pool = new ThreadPoolExecutor(10,
                10,
                30,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(10));
        try { 
            for (int i = 0; i < 10; i++) {
                futures.add(pool.submit(task));
            }
            startGate.countDown();
            for (Future<Void> future : futures) {
                future.get();
            }
        } finally {
            pool.shutdown();
            if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        }

        System.out.println("login = " + counts.get("login"));

    }
}
