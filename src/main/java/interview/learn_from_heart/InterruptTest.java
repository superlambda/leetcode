package interview.learn_from_heart;

public class InterruptTest {
    public static void main(String[] args) {
        Thread.currentThread().interrupt();

        System.out.println(
                Thread.currentThread().isInterrupted());

        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            System.out.println("Interrupted!");
        }

        System.out.println(
                Thread.currentThread().isInterrupted());
    }
}
