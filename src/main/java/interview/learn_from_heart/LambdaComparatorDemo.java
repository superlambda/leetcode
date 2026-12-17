package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * 写法 B：Lambda——同样的排序契约，更少样板。
 * 
 * LambdaComparatorDemo
 */
public class LambdaComparatorDemo {
    public static void main(String[] args) {
        List<String> names = new ArrayList<>(Arrays.asList("bob", "Alice", "amy"));
        names.sort((left, right) -> {
            int byLength = Integer.compare(left.length(), right.length());
            return byLength != 0 ? byLength : left.compareTo(right);
        });
        System.out.println(names); // [amy, bob, Alice]

        // final int offset = 10;
        // IntUnaryOperator operator = value -> value + offset;
        List<String> mutableNames = new ArrayList<>();

        mutableNames.add("Alice");

        Runnable task = () -> {
            mutableNames.add("Bob");
        };

        task.run();

        System.out.println(mutableNames);
    }
}
