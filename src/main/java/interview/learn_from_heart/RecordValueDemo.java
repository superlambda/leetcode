package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.List;

/**
 * 写法 C：record——用 canonical constructor 维护不变量，必要时防御性复制。
 * 
 * RecordValueDemo
 */
public class RecordValueDemo {
    record Point(int x, int y) {
        Point {
            if (x < 0 || y < 0) {
                throw new IllegalArgumentException("negative coordinate");
            }
            // x = Math.max(0, x); // 合法：修改参数
            // this.x = x; // 编译错误
        }
    }

    record Snapshot(List<String> labels) {
        Snapshot {
            labels = List.copyOf(labels);
        }
    }

    public static void main(String[] args) {
        System.out.println(new Point(1, 2).equals(new Point(1, 2)));
        List<String> labels = new ArrayList<>(List.of("reader"));
        Snapshot snapshot = new Snapshot(labels);
        labels.add("admin");
        System.out.println(snapshot.labels());
        snapshot.labels().add("admin"); // java.lang.UnsupportedOperationException
    }

}
