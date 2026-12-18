package interview.learn_from_heart;

import java.io.IOException;

/**
 * 写法 A：反例——朴素 finally 会用关闭异常覆盖业务异常。
 * FinallyMaskingDemo
 */
public class FinallyMaskingDemo {
    static final class Resource implements AutoCloseable {
        void use() throws IOException {
            throw new IOException("work failed");
        }
        @Override 
        public void close() throws IOException {
            throw new IOException("close failed");
        }
    }

    public static void main(String[] args) {
        try {
            Resource resource = new Resource();
            try {
                resource.use();
            } finally {
                resource.close();
            }
        } catch (IOException e) {
            System.out.println(e.getMessage()); // close failed，原业务异常丢失
        }
    }

}
