package interview.learn_from_heart;

import java.util.HashMap;
import java.util.Map;

/**
 * 写法 A：线程封闭的 HashMap——没有共享就不需要额外同步。
 * ConfinedHashMapDemo
 */
public class ConfinedHashMapDemo {
    // public static void main(String[] args) {
    //     Map<String, Integer> counts = new HashMap<>();
    //     for (int i = 0; i< 2_000; i++) {
    //         counts.put("orders", counts.getOrDefault("orders", 0) + 1);
    //     }
    //     System.out.println(counts.get("orders")); // 2000
    // }
    public static void main(String[] args) {
        Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < 2_000; i++) {
            counts.put("orders", counts.getOrDefault("orders", 0) + 1);
        }
        System.out.println(counts.get("orders")); // 2000
    }

}
