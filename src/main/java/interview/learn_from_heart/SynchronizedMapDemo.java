package interview.learn_from_heart;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 写法 B：synchronizedMap——复合操作与遍历使用包装器本身作为锁。
 * 
 * SynchronizedMapDemo
 */
public class SynchronizedMapDemo {
    public static void main(String[] args) throws InterruptedException{
        Map<String, Integer> counts = Collections.synchronizedMap(new HashMap<>());
        Runnable task = () -> {
            for (int i = 0; i < 1_000; i++) {
                synchronized(counts) {
                    counts.put("orders", counts.getOrDefault("orders", 0) + 1);
                }
            }
        };
        Thread first = new Thread(task);
        Thread second = new Thread(task);
        first.start();
        second.start();
        first.join();
        second.join();
        synchronized(counts) {
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                System.out.println(entry); // orders=2000
                
            }
        }
    }
}
