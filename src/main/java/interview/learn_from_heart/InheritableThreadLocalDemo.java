package interview.learn_from_heart;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 写法 B：InheritableThreadLocal——演示它为何不是线程池上下文传播器。
 * InheritableThreadLocal
 */
public class InheritableThreadLocalDemo {
    private static final InheritableThreadLocal<String> USER = new InheritableThreadLocal<>();

    public static void main(String[] args) throws Exception{
        USER.set("alice");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            System.out.println(pool.submit(() -> USER.get()).get()); // alice
            USER.set("bob");
            System.out.println(pool.submit(() -> USER.get()).get()); // 仍是 alice
        } finally {
            USER.remove();
            pool.shutdown(); // 教学中结束该工作线程，不把污染留给长寿命池
        }
    }

}
