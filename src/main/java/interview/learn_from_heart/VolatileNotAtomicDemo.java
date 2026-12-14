package interview.learn_from_heart;

import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;

/**
 * 反例——volatile 读改写依然会丢更新。用 barrier 构造确定性交错，而不是靠概率碰撞。
 * VolatileNotAtomicDemo
 */
public class VolatileNotAtomicDemo {

    private static volatile int value;

    private static void increment(CyclicBarrier barrier) {
        int before = value;
        try {
            barrier.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException();
        } catch (BrokenBarrierException e) {
            throw new IllegalStateException();
        }
        value = before + 1;
    }

    public static void main(String[] args) throws InterruptedException{
        CyclicBarrier barrier = new CyclicBarrier(2);
        Thread first = new Thread(() -> increment(barrier));
        Thread second = new Thread(() -> increment(barrier));
        first.start();
        second.start();
        first.join();
        second.join();
        System.out.println(value); // 1, 而不是 2
    }
}
