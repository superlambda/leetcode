package interview.learn_from_heart;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 写法 C：ConcurrentHashMap——用 merge 表达单键原子更新。
 * ConcurrentHashMapDemo
 */
public class ConcurrentHashMapDemo {
    public static void main(String[] args) throws InterruptedException{
        ConcurrentMap<String, Integer> counts = new ConcurrentHashMap<>();
        Runnable task = () -> {
            for (int i = 0; i < 1_000; i++) {
                counts.merge("orders", 2, Integer::sum);
            }
        };
        Thread first = new Thread(task);
        Thread second = new Thread(task);
        first.start();
        second.start();
        first.join();
        second.join();
        System.out.println(counts.get("orders")); // 4000
    }
}
