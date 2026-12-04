package interview.learn.from.heart;

import java.util.HashMap;
import java.util.Map;

public class HashMapDemo {
    public static void main(String[] args) {
        int expectedEntries = 100;
        int initialCapacity = (int) Math.ceil(expectedEntries / 0.75d);
        Map<String, Integer> stock = new HashMap<>(initialCapacity);
        stock.put("book", 12);
        stock.merge("book", -2, Integer::sum);
        stock.put(null, 0);
        System.out.println(stock.get("book"));
        System.out.println(stock.containsKey(null));
    }
}
