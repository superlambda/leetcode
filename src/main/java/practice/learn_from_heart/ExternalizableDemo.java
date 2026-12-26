package practice.learn_from_heart;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectInputStream;
import java.io.ObjectOutput;
import java.io.ObjectOutputStream;

public class ExternalizableDemo {
    public static final class Profile implements Externalizable {
        private static final long serialVersionUID = 1L;
        private String name;

        public Profile() {
        }

        Profile(String name) {
            this.name = name;
        }

        @Override
        public void writeExternal(ObjectOutput output) throws IOException {
            output.writeInt(1);
            output.writeUTF(name);
        }

        @Override
        public void readExternal(ObjectInput input) throws IOException {
            if (input.readInt() != 1) {
                throw new IOException("unsupported version");
            }
            String restored = input.readUTF();
            if (restored.isEmpty()) {
                throw new IOException("empty name");
            }
            name = restored;
        }
    }

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(new Profile("Ada"));
        }
        try (ObjectInputStream input = new ObjectInputStream(
                new ByteArrayInputStream(bytes.toByteArray()))) {
            System.out.println(((Profile) input.readObject()).name);
        }
    }
}
