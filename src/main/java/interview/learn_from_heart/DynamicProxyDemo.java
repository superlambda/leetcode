package interview.learn_from_heart;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * 写法 B：JDK 动态代理——显式处理 Object 方法与目标异常。
 * 
 * DynamicProxyDemo
 */
public class DynamicProxyDemo {
    public interface Greeting {
        String greet(String name);
    }

    private static final class RealGreeting implements Greeting {
        @Override
        public String greet(String name) {
            return "Hello, " + name;
        }
    }

    public static void main(String[] args) {
        Greeting target = new RealGreeting();
        Greeting proxy = (Greeting) Proxy.newProxyInstance(
                Greeting.class.getClassLoader(), new Class<?>[] { Greeting.class },
                (proxyObject, method, arguments) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        if (method.getName().equals("equals")) {
                            return proxyObject == arguments[0];
                        }
                        if (method.getName().equals("hashCode")) {
                            return System.identityHashCode(proxyObject);
                        }
                        return "GreetingProxy";
                    }
                    // 计时代码只说明 around advice 的位置，不是可靠 benchmark；
                    // 这里有意选择 proxy identity 的 equals/hashCode 协议，不能无意识地转发给 target。


                    long start = System.nanoTime();
                    try {
                        return method.invoke(target, arguments);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    } finally {
                        System.out.println(method.getName() + ":ns=" + (System.nanoTime() - start));
                    }
                });
            System.out.println(proxy.greet("Ada"));
            System.out.println(proxy.equals(proxy));
    }

}
