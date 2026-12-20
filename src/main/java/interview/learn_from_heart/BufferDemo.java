package interview.learn_from_heart;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class BufferDemo {

    public static void main(String[] args) {

        ByteBuffer buffer = ByteBuffer.allocate(10);

        // Write
        buffer.put("JAVA".getBytes(StandardCharsets.UTF_8));

        System.out.println(buffer.position()); // 4
        System.out.println(buffer.limit()); // 10

        // Switch to read mode
        buffer.flip();

        System.out.println(buffer.position()); // 0
        System.out.println(buffer.limit()); // 4

        byte[] data = new byte[buffer.remaining()];
        buffer.get(data);

        System.out.println(new String(data, StandardCharsets.UTF_8));
        // JAVA

        // Prepare for another write
        buffer.clear();

        System.out.println(buffer.position()); // 0
        System.out.println(buffer.limit()); // 10
    }
}
