package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 写法 C：方法引用 + Stream——表达转换结果，不修改源列表。
 * 
 * MethodReferenceStreamDemo
 */
public class MethodReferenceStreamDemo {
    public static void main(String[] args) {
        List<String> names = Arrays.asList("bob", "Alice", "amy");
        List<String> sorted = names.stream()
                .sorted(Comparator.comparingInt(String::length)
                        .thenComparing(Comparator.naturalOrder()))
                .collect(Collectors.toCollection(ArrayList::new));
        System.out.println(sorted); // [amy, bob, Alice]
        System.out.println(names); // [bob, Alice, amy]

    }
}
