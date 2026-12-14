package interview.learn_from_heart;

/**
 * 写法 A：先写数据，再用 volatile 标志发布一次。
 * VolatilePublicationDemo
 */
public class VolatilePublicationDemo {

    private static int payload;
    private static volatile boolean ready;

    public static void main(String[] args)  throws InterruptedException{
        Thread reader = new Thread( () -> {
            while (!ready) {
                Thread.onSpinWait();
            }
            System.out.println(payload);
        });
        reader.start();
        payload = 42;
        ready = true;
        reader.join();
    }

}
