package interview.learn.from.heart;

import java.util.NavigableMap;
import java.util.TreeMap;

public class TreeMapDemo {

    public static void main(String[] args) {
        NavigableMap<Integer, String> events = new TreeMap<>();
        events.put(100, "created");
        events.put(200, "paid");
        events.put(300, "shipped");
        System.out.println(events.floorEntry(250)); // 200=paid
        System.out.println(events.subMap(100, true, 300, false)); //{100=created, 200=paid}
    }
}
