package interview.learn_from_heart;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * 写法 C：MethodHandle——先链接一个有明确调用类型的句柄。
 * 
 * MethodHandleDemo
 */
public class MethodHandleDemo {
    public static class Service {
        public String greet(String name) {
            return "Hello, " + name;
        }
    }

    public static void main(String[] args) throws Throwable {
        MethodHandle handle = MethodHandles.lookup().findVirtual(Service.class,
                "greet", MethodType.methodType(String.class, String.class));
        String result = (String) handle.invokeExact(new Service(), "Ada");
        System.out.println(result);
    }
}
