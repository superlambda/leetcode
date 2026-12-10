package interview.learn_from_heart;

import java.io.InputStream;

/**
 * 写法 B：受限 child-first loader——相同类名不代表相同类型。
 * IsolatedLoaderDemo
 */
public class IsolatedLoaderDemo {
    public static class Plugin {
    }
    private static final class ByteLoader extends ClassLoader {
        private final String target;
        private final byte[] bytecode;
        private ByteLoader (String target, byte[] bytecode) {
            super(IsolatedLoaderDemo.class.getClassLoader());
            this.target = target;
            this.bytecode = bytecode.clone();
        }

        @Override 
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException{
            synchronized (getClassLoadingLock(name)) {
                if(!name.equals(target)) {
                    return super.loadClass(name, resolve);
                }
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    loaded = defineClass(name, bytecode, 0, bytecode.length);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        }
    }
    public static void main(String[] args) throws Exception{
        String name = Plugin.class.getName();
        byte[] bytecode;
        try (InputStream input = IsolatedLoaderDemo.class.getResourceAsStream(
            "/" + name.replace('.', '/') + ".class"
        )){
            if (input == null) {
                throw new IllegalStateException("missing class bytes");
            }
            bytecode = input.readAllBytes();
        }

        Class<?> first = new ByteLoader(name, bytecode).loadClass(name);
        Class<?> second = new ByteLoader(name, bytecode).loadClass(name);
        System.out.println(first.getName().equals(second.getName())); // true
        System.out.println(first == second); // false
        System.out.println(first.isInstance(second.getDeclaredConstructor().newInstance())); // false
    }
}
