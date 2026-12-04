package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

public class VirtualThreadsDemo {
    public static void main(String[] args) throws Exception {
        Semaphore downstream = new Semaphore(2);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                int id = i;
                futures.add(executor.submit(() -> {
                    downstream.acquire();
                    try {
                        Thread.sleep(10); // 仅模拟阻塞 IO，不用于协调正确性
                        return id;
                    } finally {
                        downstream.release();
                    }
                }));

            }
            int sum = 0;
            for (Future<Integer> future: futures) {
                sum += future.get();
            }
            System.out.println(sum); // 15
        } 
    }
}
