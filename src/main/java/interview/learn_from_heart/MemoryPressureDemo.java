package interview.learn_from_heart;

import java.util.ArrayDeque;
import java.util.Deque;

public class MemoryPressureDemo {
    public static void main(String[] args) {
        Deque<byte[]> window = new ArrayDeque<>();
        long checksum = 0;
        for (int i = 0; i < 2_000; i++) {
            byte[] block = new byte[64 * 1024];
            block[0] = (byte) i;
            window.addLast(block);
            if (window.size() > 64) {
                checksum += window.removeFirst()[0];
            }
        }
        System.out.println("retained=" + window.size() + ", checksum=" + checksum);

    }
}
