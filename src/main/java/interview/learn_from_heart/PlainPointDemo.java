package interview.learn_from_heart;

import java.util.Objects;

/**
 * 写法 B：传统 final 值类——显式维护样板和不变量。
 * 
 * PlainPointDemo
 */
public class PlainPointDemo {
    static final class Point {
        private final int x;
        private final int y;

        Point(int x, int y) {
            if (x < 0 || y < 0) {
                throw new IllegalArgumentException("negative coordinate");
            }
            this.x = x;
            this.y = y;
        }

        int x() {
            return x;
        };

        int y() {
            return y;
        };

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Point)) {
                return false;
            }
            Point that = (Point) other;
            return x == that.x && y == that.y;
        }

        @Override
        public int hashCode() {
            return Objects.hash(x, y);
        }

        @Override
        public String toString() {
            return "Point[x=" + x + ", y=" + y + "]";
        }
    }
    public static void main(String[] args) {
        System.out.println(new Point(1, 2).equals(new Point(1, 2))); // true
    }

}
