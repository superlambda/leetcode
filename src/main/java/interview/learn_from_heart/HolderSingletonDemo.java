package interview.learn_from_heart;

/**
 * 写法 B：Initialization-on-demand holder——由类初始化保证发布。
 * HolderSingletonDemo
 */
public class HolderSingletonDemo {

    private HolderSingletonDemo() {
    }

    private static class Holder {
        private static final HolderSingletonDemo INSTANCE = new HolderSingletonDemo();
    }

    public static HolderSingletonDemo instance() {
        return Holder.INSTANCE;
    }
    public static void main(String[] args) {
        System.out.println(instance() == instance()); // true
    }

}
