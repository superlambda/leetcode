package interview.learn_from_heart;

import java.util.concurrent.locks.ReentrantLock;

public class ReentrantLockCounterDemo {
    private final ReentrantLock lock = new ReentrantLock();
    private int value;
    public void increment() {
        lock.lock();
        try {
            value++;
        } finally {
            lock.unlock();
        }
    }

    public int get() {
        lock.lock();
        try {
            return value;
        } finally {
            lock.unlock();
        }
    }

    public static void main(String[] args) throws InterruptedException{
        ReentrantLockCounterDemo counter = new ReentrantLockCounterDemo();
        
        Runnable task = () -> {
            for (int i=0; i < 10_000; i++){
                counter.increment();
            }
        };
        Thread first = new Thread(task);
        Thread second = new Thread(task);
        first.start();
        second.start();
        first.join();
        second.join();
        System.out.println(counter.get()); // 20000
    }

}
