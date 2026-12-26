package practice.learn_from_heart;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

/**
 * 写法 A：Serializable——默认对象图协议，明确 UID 与过滤规则。
 * 
 * NativeSerializationDemo
 */
public class NativeSerializationDemo {
    private static final class User implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String name;
        private transient String token;

        private User(String name, String token) {
            this.name = name;
            this.token = token;
        }
    }

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(new User("Ada", "secret"));
        }
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            input.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                    "maxdepth=5;maxrefs=20;maxbytes=4096;maxarray=100;"
                            + "practice.learn_from_heart.NativeSerializationDemo$User;java.lang.String;!*"));
            User restored = (User) input.readObject();
            System.out.println(restored.name + ":token=" + restored.token); // Ada:token=null
        }
    }

}
