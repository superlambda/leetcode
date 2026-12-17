package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 写法 A：匿名内部类——显式实现 Comparator。
 * AnonymousComparatorDemo
 */
public class AnonymousComparatorDemo {
    public static void main(String[] args) {
        List<String> names = new ArrayList<>(Arrays.asList("bob", "Alice", "amy"));
        Collections.sort(names, new Comparator<String>() {
            @Override 
            public int compare(String left, String right) {
                int byLength = Integer.compare(left.length(), right.length());
                return byLength !=0 ? byLength : left.compareTo(right);
            }
        });
        System.out.println(names); // [amy, bob, Alice]
    }
}
