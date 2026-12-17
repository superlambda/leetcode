package interview.learn_from_heart;

import java.util.stream.LongStream;

/**
 * 写法 D：串行 / 并行归约——先保证运算可正确拆分，再讨论加速。
 * 
 * ParallelReductionDemo
 */
public class ParallelReductionDemo {
    public static void main(String[] args) {
        long sequential = LongStream.rangeClosed(1, 1_000_000).sum();
        long parallel = LongStream.range(1, 1_000_000).parallel().sum();
        System.out.println(sequential); // 500000500000
        System.out.println(sequential == parallel); // true
    }
}
