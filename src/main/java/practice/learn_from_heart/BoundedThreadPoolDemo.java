package practice.learn_from_heart;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 写法 A：显式有界线程池，确定性触发拒绝。
 * BoundedThreadPoolDemo
 */
public class BoundedThreadPoolDemo {

    // JDK 19+ 的 ExecutorService 是 AutoCloseable,JDT 只认 close()/try-with-resources;
    // 这里的 shutdown() + awaitTermination() 已是等价的优雅关闭,故抑制该误报。
    // @SuppressWarnings("resource")
    // public static void main(String[] args) throws InterruptedException{
    //     ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 2, 
    //         30, 
    //         TimeUnit.SECONDS,
    //         new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.AbortPolicy());
    //     CountDownLatch release = new CountDownLatch(1);
    //     AtomicInteger completed = new AtomicInteger();
    //     Runnable task = () -> {
    //         try{
    //             release.await();
    //             completed.incrementAndGet();
    //         } catch (InterruptedException e) {
    //             Thread.currentThread().interrupt();
    //         }
    //     };
    //     try {
    //         pool.execute(task);
    //         pool.execute(task);
    //         pool.execute(task);
    //         try {
    //             pool.execute(task);
    //         } catch (RejectedExecutionException e) {
    //             System.out.println("rejected");
    //         }
    //     } finally {
    //         release.countDown();
    //         pool.shutdown();
    //         if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
    //             pool.shutdownNow();
    //         }
    //     }
    //     System.out.println(completed.get()); // 3
    // }
    
    // JDK 19+ 的写法
    // public static void main(String[] args) {
    //     CountDownLatch release = new CountDownLatch(1);
    //     AtomicInteger completed = new AtomicInteger();
    //     try (ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 2,
    //         30,
    //         TimeUnit.SECONDS,
    //         new ArrayBlockingQueue<>(1),
    //         new ThreadPoolExecutor.AbortPolicy())) {
    //         Runnable task = () -> {
    //             try {
    //                 release.await();
    //                 completed.incrementAndGet();
    //             } catch (InterruptedException e) {
    //                 Thread.currentThread().interrupt();
    //             }
    //         };
    //         try {
    //             pool.execute(task);
    //             pool.execute(task);
    //             pool.execute(task);
    //             try {
    //                 pool.execute(task);
    //             } catch (RejectedExecutionException e) {
    //                 System.out.println("rejected");
    //             }
    //         } finally {
    //             release.countDown();
    //         }
    //     }
    //     System.out.println(completed.get());
    // }


    // Use Callable and Future
    // @SuppressWarnings("resource")
    // public static void main(String[] args) throws InterruptedException{
    //     ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 2, 
    //         30, 
    //         TimeUnit.SECONDS, new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.AbortPolicy());
    //         CountDownLatch release = new CountDownLatch(1);
    //         AtomicInteger completed = new AtomicInteger();
    
    //         Callable<AtomicInteger> task = () -> {
    //             try {
    //                 release.await();
    //                 completed.incrementAndGet();
    //             } catch (InterruptedException e) {
    //                 Thread.currentThread().interrupt();
    //             }
    //             return completed;
    //         };
    //         try {
    //             pool.submit(task);
    //             pool.submit(task);
    //             pool.submit(task);
    //             try {
    //                 Future<AtomicInteger> result = pool.submit(task);
    //             } catch (RejectedExecutionException e) {
    //                 System.out.println("Rejected");
    //             }
    //         } finally {
    //             release.countDown();
    //             pool.shutdown();
    //             if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
    //                 pool.shutdownNow();
    //             }
    //         }
    //         System.out.println(completed.get()); // 3
    // }
    // Use Callable and auto closeable
    public static void main(String[] args) {
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger completed = new AtomicInteger();
        try (ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 2, 
            30, 
            TimeUnit.SECONDS, 
            new ArrayBlockingQueue<>(1),
            new ThreadPoolExecutor.AbortPolicy())) {
            
                Callable<AtomicInteger> task = () -> {
                    try {
                        release.await();
                        completed.incrementAndGet();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return completed;
                };
                try {
                    pool.submit(task);
                    pool.submit(task);
                    pool.submit(task);
                    try {
                        Future<AtomicInteger> result = pool.submit(task);
                    } catch (RejectedExecutionException e) {
                        System.out.println("Rejected");
                    }
                } finally {
                    release.countDown();
                }

        }
        System.out.println(completed);
    }

}
