package interview.learn_from_heart;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;

public class FileVisitorDemo {
    public static void main(String[] args) throws IOException {

        Path root = Path.of("/Users/yingjieliu/workspace/leetcode");

        Files.walkFileTree(root, new SimpleFileVisitor<>() {

            @Override
            public FileVisitResult visitFile(
                    Path file,
                    BasicFileAttributes attrs) {

                if (attrs.isRegularFile()) {
                    System.out.println(file);
                }

                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(
                    Path file,
                    IOException exc) {

                System.err.println(
                        "Failed to visit: " + file + ", " + exc);

                return FileVisitResult.CONTINUE;
            }
        });
    }

}
