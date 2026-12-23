package interview.learn_from_heart;

/**
 * 写法 A：switch 集中分派——少量且稳定的操作。
 * EnumSwitchStrategyDemo
 */
public class EnumSwitchStrategyDemo {
    enum Operation {ADD, MULTIPLY}

    static long apply (Operation operation, long left, long right) {
        switch (operation) {
            case ADD:
                return Math.addExact(left, right);
            case MULTIPLY:
                return Math.multiplyExact(left, right);
            default:
                throw new AssertionError(operation);
        }
    }
    public static void main(String[] args) {
        System.out.println(apply(Operation.ADD, 2, 3)); // 5
    }

}
