package interview.learn_from_heart;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 写法 A：Future——先提交独立任务，再在边界等待。
 * FutureBlockingDemo
 */
public class FutureBlockingDemo {
    public static void main(String[] args) throws Exception{
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> price = pool.submit(() -> 100);
            Future<Integer> shipping = pool.submit(() -> 5);
            System.out.println(price.get() + shipping.get());
            
        } finally {
            pool.shutdown();
        }
    }

}
