package practice.learn_from_heart;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 写法 A：类型参数 + PECS——生产者 extends，消费者 super。
 * PecsDemo
 */
public class PecsDemo {
    private static <T> void appendAll(List<? extends T> source, List<? super T> target) {
        for (T value : source) {
            target.add(value);
        }
    }

    // public static void main(String[] args) {
    // List<Integer> integers = Arrays.asList(1, 2, 3);
    // List<Number> numbers = new ArrayList<>();
    // numbers.add(0.5);
    // appendAll(integers, numbers);
    // System.out.println(numbers); // [0.5, 1, 2, 3]
    // }

    public static void main(String[] args) {
        // Integer[] integers = new Integer[3];

        // Number[] numbers = integers; // 合法！

        // numbers[0] = 3.14; // 编译通过 运行java.lang.ArrayStoreException

        List<Integer> integers = new ArrayList<>();
        List<Double> doubles = new ArrayList<>();

        List<? extends Number> source;

        source = integers;
        source = doubles;
        // source.add(10);

        // List<Integer> integers = new ArrayList<>();
        List<Number> numbers = new ArrayList<>();
        List<Object> objects = new ArrayList<>();

        List<? super Integer> target;

        target = integers;
        target = numbers;
        target = objects;
        target.add(10);
    }

    private void test() {
        List<? super Integer> list = new ArrayList<Number>();
        // A
        list.add(10);

        // B
        // list.add(10.5);

        // C
        // Integer value = list.get(0);

        // D
        Object value2 = list.get(0);

        // E
        list.add(null);
    }

    private void test2() {
        // List<? super Integer> list = new ArrayList<Number>();

        // Number n = 10;

        // list.add(n); // 编译错误
        List<? extends Number> list = new ArrayList<Integer>();
        Number n = list.get(0);

        Object n2 = list.get(0);

        // list.add(10);

        list.add(null);
    }
}
