package interview.learn_from_heart;

public class LambdaDemo {
    public static void main(String[] args) {

        Runnable task = () ->
            System.out.println("Hello Lambda");

        task.run();
    }

}
