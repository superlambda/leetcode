package interview.learn_from_heart;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * 写法 A：运行时注解 + Method.invoke。
 * ReflectionAnnotationDemo
 */
public class ReflectionAnnotationDemo {
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    @interface Audited {
        String value();
    }

    public static class Service {
        @Audited("greeting")
        public String greet(String name) {
            return "Hello, " + name;
        }
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        Method method = Service.class.getMethod("greet", String.class);
        System.out.println(method.getAnnotation(Audited.class).value());
        try {
            System.out.println(method.invoke(new Service(), "Ada"));
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("target failed", e.getCause());
        }
    }
}
