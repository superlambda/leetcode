package interview.learn_from_heart;

import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicStampedReference;

/**
 * 写法 C：AtomicStampedReference——显式检测逻辑 ABA。
 * 这里按顺序模拟“另一个线程在观察与更新之间完成 A→B→A”，避免用不稳定调度掩盖问题本身。
 * AbaDemo
 */
public class AbaDemo {
    public static void main(String[] args) {
        Object a = new Object();
        Object b = new Object();
        AtomicReference<Object> plain = new AtomicReference<>(a);
        Object observed = plain.get();
        plain.compareAndSet(a, b);
        plain.compareAndSet(b, a);
        System.out.println(plain.compareAndSet(observed, new Object())); // true
        AtomicStampedReference<Object> stamped = new AtomicStampedReference<Object>(a, 0);
        int[] stamp = new int[1];
        Object observedWithStamp = stamped.get(stamp);
        stamped.compareAndSet(a, b, 0, 1);
        stamped.compareAndSet(b, a, 1, 2);
        System.out.println(stamped.compareAndSet(observedWithStamp, new Object(), stamp[0], stamp[0] + 1)); // false
    }
}
