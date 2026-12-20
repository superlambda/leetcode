package interview.learn_from_heart;

/**
 * 写法 A：volatile + DCL 单例。
 * 
 * DclSingletonDemo
 */
public class DclSingletonDemo {

    private static volatile DclSingletonDemo instance;

    private DclSingletonDemo() {   
    }
    public static DclSingletonDemo instance() {
        DclSingletonDemo result = instance;
        if (result == null) {
            synchronized (DclSingletonDemo.class) {
                result = instance;
                if (result == null) {
                    result = new DclSingletonDemo();
                    instance = result;
                }
            }
        }
        return result;
    }
    public static void main(String[] args) {
        System.out.println(instance() == instance()); // true
    }
}
