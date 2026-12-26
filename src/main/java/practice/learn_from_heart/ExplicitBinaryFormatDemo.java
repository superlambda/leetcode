package practice.learn_from_heart;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * 写法 D：显式数据格式——不用任意对象图恢复，自己维护版本与校验。
 * 
 * ExplicitBinaryFormatDemo
 */
public class ExplicitBinaryFormatDemo {
    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(0);
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.write(1); // format version
            output.writeUTF("Ada");
            output.writeInt(37);
        }
        try (DataInputStream input = new DataInputStream(
                new ByteArrayInputStream(bytes.toByteArray()))) {
            if (input.readInt() != 1) {
                throw new IOException("unsupported version");
            }
            String name = input.readUTF();
            int age = input.readInt();
            if (age < 0 || age > 150 || input.read() != -1) {
                throw new IOException("invalid payload");
            }
            System.out.println(name + ":" + age);
        }
    }

}
