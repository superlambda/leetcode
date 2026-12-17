package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

public class LambdaIdentityDemo {
    static Runnable create() {
        return () -> System.out.println("Hello");
    }

    public static void main(String[] args) {

        Runnable a = create();
        Runnable b = create();

        System.out.println(a == b);

        Function<String, Integer> parser = value -> Integer.parseInt(value);
        Integer result = parser.apply("123");
        Supplier<List<String>> supplier = () -> new ArrayList<>();
        // List<String> names = supplier.get();

        // Function<Integer, ArrayList<String>> factory = ArrayList::new;
        // Function<Integer, ArrayList<String>> factory = size -> new ArrayList<>(size);
        UnaryOperator<String> f = String::toUpperCase;

        List<String> names = new ArrayList<>(List.of("Alice", "Bob"));

        List<String> result2 = names.stream()
                .filter(name -> name.length() > 3)
                .map(String::toUpperCase)
                .sorted()
                .toList();
        System.out.println(result2);

        Stream<String> stream = names.stream()
                .filter(name -> name.length() > 3)
                .map(String::toUpperCase);

        // 到这里通常还没有执行遍历

        List<String> result3 = stream.toList();
        // 到这里才触发流水线执行
        System.out.println(result3);

    }
}
