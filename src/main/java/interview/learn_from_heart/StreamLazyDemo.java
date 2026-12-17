package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class StreamLazyDemo {

    public static void main(String[] args) {

        List<String> names = List.of("bob", "Alice", "amy");

        var stream = names.stream()
                .filter(name -> {
                    System.out.println("filter: " + name);
                    return name.length() > 3;
                })
                .map(name -> {
                    System.out.println("map: " + name);
                    return name.toUpperCase();
                });

        System.out.println("Pipeline created");

        List<String> result = stream.collect(Collectors.toCollection(ArrayList::new));
        result.add("yingjie");
        System.out.println("Result: " + result);

        // List<String> names = List.of("Alice", "Bob", "Charlie");

        // long count = names.stream()
        // .filter(name -> {
        // System.out.println("filter: " + name);
        // return name.length() > 3;
        // })
        // .map(name -> {
        // System.out.println("map: " + name);
        // return name.toUpperCase();
        // })
        // .count();

        // System.out.println("count = " + count);

        // boolean found = List.of("Alice", "Bob", "Charlie")
        // .stream()
        // .peek(System.out::println)
        // .anyMatch(name -> name.startsWith("B"));

        // System.out.println(found);

        List<Integer> numbers = List.of(1, 2, 3, 4, 5);

        int sum = numbers.stream()
                .mapToInt(Integer::intValue)
                .sum();
        System.out.println(sum);

        int sum2 = numbers.parallelStream()
                .mapToInt(Integer::intValue)
                .sum();

        List<Integer> result4 = IntStream.rangeClosed(1, 1000)
                .parallel()
                .boxed()
                .collect(Collectors.toList());

        Supplier<List<String>> factory = () -> new ArrayList<>();

        List<String> result5 = names.stream()
                .filter(name -> name.length() > 3)
                .map(String::toUpperCase)
                .toList();

    }

}
