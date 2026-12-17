package interview.learn_from_heart;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class ExplicitContextDemo {
    private static final class Context {
        private final String traceId;
        private Context (String traceId) {
            this.traceId = traceId;
        }
    }

    private static String handle(Context context) {
        return "handled:" + context.traceId;
    }

    public static void main(String[] args) throws Exception{
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Context first = new Context("request-1");
            Context second = new Context("request-2");
            Future<String> a = pool.submit(() -> handle(first));
            Future<String> b = pool.submit(() -> handle(second));
            System.out.println(a.get());
            System.out.println(b.get());
        } finally {
            pool.shutdown();
        }
    }

}
