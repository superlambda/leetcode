package interview.learn_from_heart;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import static java.nio.file.StandardWatchEventKinds.*;

public class WatchServiceDemo {

    public static void main(String[] args) throws Exception {

        Path directory = Path.of("/Users/yingjieliu/workspace/leetcode");

        try (WatchService watcher = FileSystems.getDefault().newWatchService()) {

            directory.register(
                    watcher,
                    ENTRY_CREATE,
                    ENTRY_MODIFY,
                    ENTRY_DELETE);

            while (true) {

                WatchKey key = watcher.take();

                for (WatchEvent<?> event : key.pollEvents()) {

                    WatchEvent.Kind<?> kind = event.kind();

                    if (kind == OVERFLOW) {
                        System.out.println("Events lost!");
                        continue;
                    }

                    Path filename = (Path) event.context();

                    System.out.println(
                            kind.name() + ": " + filename);
                }

                if (!key.reset()) {
                    break;
                }
            }
        }
    }
}
