package interview.learn_from_heart;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 写法 A：传统流——缓冲、循环复制，明确字符编码。
 * BlockingIoDemo
 */
public class BlockingIoDemo {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("blocking-io-");
        Path source = directory.resolve("source.txt");
        Path target = directory.resolve("target.ext");
        try {
            Files.write(source, "你好, IO".getBytes(StandardCharsets.UTF_8));
            try (InputStream input = new BufferedInputStream(Files.newInputStream(source));
                    OutputStream output = new BufferedOutputStream(Files.newOutputStream(target))) {
                byte[] buffer = new byte[4096];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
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
