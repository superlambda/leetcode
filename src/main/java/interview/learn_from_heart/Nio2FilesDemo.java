package interview.learn_from_heart;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

/**
 * 写法 C：NIO.2 Files / Path——普通文件操作优先用高层 API。
 * Nio2FilesDemo
 */
public class Nio2FilesDemo {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("nio2-files-");
        Path source = directory.resolve("source.txt");
        Path target = directory.resolve("target.txt");

        try {
            Files.write(source, "first\nsecond\n".getBytes(StandardCharsets.UTF_8));
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            try (Stream<String> lines = Files.lines(target, StandardCharsets.UTF_8)) {
                lines.forEach(System.out::println);
            }
        } finally {
            Files.deleteIfExists(target);
            Files.deleteIfExists(source);
            Files.deleteIfExists(directory);
        }
    }
}
