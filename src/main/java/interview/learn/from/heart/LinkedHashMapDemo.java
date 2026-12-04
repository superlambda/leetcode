package interview.learn.from.heart;

import java.util.LinkedHashMap;
import java.util.Map;

public class LinkedHashMapDemo {
    public static void main(String[] args) {
        Map<String, Integer> cache = new LinkedHashMap<>(4, 0.75f, true) {
            @Override 
            protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
                return this.size() > 2;
            }
        };
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.put("c", 3);
        System.out.println(cache.keySet());


    }
}
