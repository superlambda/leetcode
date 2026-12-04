package interview.learn_from_heart;

import java.util.LinkedList;
import java.util.Queue;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class ProducerConsumerDemo {
    private final Queue<Integer> queue = new LinkedList<>();
    private final ReentrantLock lock = new ReentrantLock();
    
    // Condition: queue is not empty
    private final Condition notEmpty = lock.newCondition();

    // Condition: queue is not full
    private final Condition notFull = lock.newCondition();

    private static final int CAPACITY = 3;

    public void produce(int value) throws InterruptedException{
        lock.lock();
        try {
            while (queue.size() == CAPACITY) {
                notFull.await();
            }
            queue.offer(value);
            System.out.println("Produced: " + value);

            // Notify a waiting consumer
            notEmpty.signal();
        } finally {
            lock.unlock();
        }
    }

    public int consume() throws InterruptedException {
        lock.lock();

        try {
            while (queue.isEmpty()) {
                System.out.println(Thread.currentThread().getName() + " is waiting...");
                notEmpty.await();
            }
            int value = queue.poll();
            System.out.println("Consumed: " + value);
            // Notify a waiting producer
            notFull.signal();
            return value;
        } finally {
            lock.unlock();
        }
    }

    public static void main(String[] args) throws InterruptedException{
        ProducerConsumerDemo demo = new ProducerConsumerDemo();

        Thread consumer = new Thread(() -> {
            try {
                for (int i = 0; i < 5; i++) {
                    demo.consume();
                    Thread.sleep(500);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "Consumer");

        Thread producer = new Thread(() -> {
            try {
                for (int i = 0; i <= 5; i++) {
                    Thread.sleep(1000);
                    demo.produce(i);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "Producer");
        consumer.start();
        // Thread.sleep(1000);
        // consumer.interrupt();
        producer.start();

    }

}
