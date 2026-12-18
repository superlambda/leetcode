package interview.learn_from_heart;

import java.lang.reflect.Method;

/**
 * 写法 B：具体泛型实现——观察编译器生成的 bridge method。
 * BridgeMethodDemo
 */
public class BridgeMethodDemo {
    interface Factory<T> {
        T create();
    }

    static final class StringFactory implements Factory<String> {
        @Override 
        public String create() {
            return "value";
        }
    }
    public static void main(String[] args) {
        Factory<String> factory = new StringFactory();
        System.out.println(factory.create());
        for (Method method : StringFactory.class.getDeclaredMethods()) {
            System.out.println(method.getReturnType().getSimpleName() + "--" + method.getName()
                + ":bridge=" + method.isBridge());
        }
        // String--create:bridge=false
        // Object--create:bridge=true
    }
}
