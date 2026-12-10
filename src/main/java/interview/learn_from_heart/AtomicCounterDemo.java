package interview.learn_from_heart;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 写法 A：AtomicLong——精确的单变量原子递增。
 * AtomicCounterDemo
 */
public class AtomicCounterDemo {
    public static void main(String[] args) throws InterruptedException {
        AtomicLong counter = new AtomicLong();
        Runnable task = () -> {
            for(int i=0; i < 10_000; i++) {
                counter.incrementAndGet();
            }
        };

        Thread first = new Thread(task);
        Thread second = new Thread(task);
        first.start();
        second.start();
        first.join();
        second.join();
        System.out.println(counter.get()); // 20000

    }

}
