package interview.learn_from_heart;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 写法 A：ThreadLocal——把 set/remove 绑定到同一作用域。
 * ThreadLocalScopeDemo
 */
public class ThreadLocalScopeDemo {
    private static final ThreadLocal<String> TRACE_ID = new ThreadLocal<>();
    public static void main(String[] args) throws Exception{
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            System.out.println(pool.submit(() -> {
                TRACE_ID.set("request-1");
                try {
                    return TRACE_ID.get();
                } finally {
                    TRACE_ID.remove();
                }
            }).get());
            System.out.println(pool.submit(() -> TRACE_ID.get()).get());
        } finally {
            pool.shutdown();
        }
    }

}
