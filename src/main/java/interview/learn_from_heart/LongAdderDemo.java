package interview.learn_from_heart;

import java.util.concurrent.atomic.LongAdder;

/**
 * 写法 B：LongAdder——把高频统计更新分散出去。
 * LongAdderDemo
 */
public class LongAdderDemo {
    public static void main(String[] args) throws InterruptedException{
        LongAdder counter = new LongAdder();
        Runnable task = () -> {
            for(int i=0; i < 10_000; i++) {
                counter.increment();
            }
        };

        Thread first = new Thread(task);
        Thread second = new Thread(task);
        first.start();
        second.start();
        first.join();
        second.join();
        System.out.println(counter.sum()); // 更新已停止，此处为 20000
    }
}
