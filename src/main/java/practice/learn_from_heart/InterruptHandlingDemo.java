package practice.learn_from_heart;

import java.util.concurrent.CountDownLatch;

/**
 * 写法 C：不能向上抛 InterruptedException 时，恢复中断并退出当前任务。
 * InterruptHandlingDemo
 */
public class InterruptHandlingDemo {
    public static void main(String[] args) throws InterruptedException {
        CountDownLatch newReleased = new CountDownLatch(1);
        Runnable task = () -> {
            try {
                newReleased.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.out.println("cancelled=" + Thread.currentThread().isInterrupted());
            }
        };
        Thread worker = new Thread(task);
        worker.start();
        worker.interrupt();
        worker.join();
    }

}
