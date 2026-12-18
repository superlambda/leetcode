package interview.learn_from_heart;

import java.io.IOException;

/**
 * 写法 B：try-with-resources——主异常与 suppressed exception 都保留。
 * TryWithResourcesDemo
 */
public class TryWithResourcesDemo {
    static final class Resource implements AutoCloseable {
        private final String name;
        Resource(String name) {
            this.name = name;
        }

        @Override 
        public void close() throws IOException {
            throw new IOException("close:" + name);
        }
    }
    public static void main(String[] args) {
        try (Resource first = new Resource("first");
            Resource second = new Resource("second")) {
            throw new IOException("work failed");
        } catch (IOException e) {
            System.out.println(e.getMessage()); // work failed
            for (Throwable suppressed: e.getSuppressed()) {
                System.out.println(suppressed.getMessage()); // second，然后 first
            }
        }
    }

}
