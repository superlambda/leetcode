package interview.learn_from_heart;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class WhenCompleteExceptionDemo {
public static void main(String[] args) {
        test("Case 1: normal + normal", false, false);
        test("Case 2: normal + callback failure", false, true);
        test("Case 3: upstream failure + normal", true, false);
        test("Case 4: upstream failure + callback failure", true, true);
    }

    private static void test(
            String name,
            boolean upstreamFails,
            boolean callbackFails) {

        System.out.println("\n--- " + name + " ---");

        CompletableFuture<Integer> future =
                CompletableFuture.supplyAsync(() -> {
                    if (upstreamFails) {
                        throw new RuntimeException("Original failure");
                    }
                    return 100;
                });

        CompletableFuture<Integer> result =
                future.whenComplete((value, ex) -> {
                    System.out.println("Callback value = " + value);
                    System.out.println("Callback exception = " + ex);

                    if (callbackFails) {
                        throw new RuntimeException("Monitoring failure");
                    }
                });

        try {
            System.out.println("Result = " + result.join());
        } catch (CompletionException e) {
            System.out.println("Result failed with: "
                    + e.getCause().getMessage());
        }

        System.out.println("Original future exceptional = "
                + future.isCompletedExceptionally());

        System.out.println("Result exceptional = "
                + result.isCompletedExceptionally());
    }
}
