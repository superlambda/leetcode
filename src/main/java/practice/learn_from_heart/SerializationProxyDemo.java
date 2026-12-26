package practice.learn_from_heart;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

/**
 * 写法 C：Serialization Proxy——重建对象时重新走构造器校验。
 * 
 * SerializationProxyDemo
 */
public class SerializationProxyDemo {
    private static final class Range implements Serializable {
        private static final long serialVersionUID = 1L;
        private final int lower;
        private final int upper;

        Range(int lower, int upper) {
            if (lower > upper) {
                throw new IllegalArgumentException("inverted range");
            }
            this.lower = lower;
            this.upper = upper;
        }

        private Object writeReplace() {
            return new RangeProxy(lower, upper);
        }

        private void readObject(ObjectInputStream input) throws InvalidObjectException {
            throw new InvalidObjectException("proxy required");
        }
    }

    private static final class RangeProxy implements Serializable {
        private static final long serialVersionUID = 1L;
        private final int lower;
        private final int upper;

        RangeProxy(int lower, int upper) {
            this.lower = lower;
            this.upper = upper;
        }

        private Object readResolve() {
            return new Range(lower, upper);
        }
    }

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(new Range(1, 3));
        }

        try (ObjectInputStream input = new ObjectInputStream(
                new ByteArrayInputStream(bytes.toByteArray()))) {
            Range restored = (Range) input.readObject();
            System.out.println(restored.lower + ".." + restored.upper); // 1..3
        }
    }

}
