package interview.learn_from_heart;

/**
 * 写法 A：Class.forName 的 initialize 参数与常量访问。
 * ClassInitializationDemo
 */
public class ClassInitializationDemo {

    static class Parent {
        static {
            System.out.println("Parent initialized");
        }
    }
    static class Child extends Parent {
        static final int CONSTANT = 42;
        static {
            System.out.println("Child initialied");
        }
    }

    public static void main(String[] args) throws ClassNotFoundException{
        System.out.println(Child.CONSTANT); //// 编译期常量，不触发 Child 初始化
        ClassLoader loader = ClassInitializationDemo.class.getClassLoader();
        Class.forName(Child.class.getName(), false,loader);
        System.out.println("loaded, not initialzied");
        Class.forName(Child.class.getName(), true, loader);
    }


}
