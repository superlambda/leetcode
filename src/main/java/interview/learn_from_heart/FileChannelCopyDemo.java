package interview.learn_from_heart;

import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * 写法 B：FileChannel + ByteBuffer——正确处理 flip 与 partial write。
 * 
 * FileChannelCopyDemo
 */
public class FileChannelCopyDemo {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("channel-copy-");
        Path source = directory.resolve("source.txt");
        Path target = directory.resolve("target.txt");

        try {
            Files.write(source, "你好, Channel".getBytes(StandardCharsets.UTF_8));
            try (FileChannel input = FileChannel.open(source, StandardOpenOption.READ);
                    FileChannel output = FileChannel.open(target, StandardOpenOption.CREATE,
                            StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = args.length > 0 && args[0].equals("direct")
                        ? ByteBuffer.allocateDirect(4096)
                        : ByteBuffer.allocate(4096);
                while (input.read(buffer) != -1) {
                    buffer.flip();
                    while (buffer.hasRemaining()) {
                        output.write(buffer);
                    }
                    buffer.clear();
                }
            }
            System.out.println(new String(Files.readAllBytes(target), StandardCharsets.UTF_8));
        } finally {
            Files.deleteIfExists(target);
            Files.deleteIfExists(source);
            Files.deleteIfExists(directory);
        }
    }

}
