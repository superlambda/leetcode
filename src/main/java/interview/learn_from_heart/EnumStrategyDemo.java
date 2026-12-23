package interview.learn_from_heart;

/**
 * 写法 B：constant-specific method body——把策略与常量放在一起。
 * 
 * EnumStrategyDemo
 */
public class EnumStrategyDemo {
    enum Operation {
        ADD {
            @Override
            long apply(long left, long right) {
                return Math.addExact(left, right);
            }
        },
        MULTIPLY {
            @Override
            long apply(long left, long right) {
                return Math.multiplyExact(left, right);
            }
        };

        abstract long apply(long left, long right);
    }

    public static void main(String[] args) {
        System.out.println(Operation.ADD.apply(2, 3)); // 5
        System.out.println(Operation.MULTIPLY.apply(2, 3)); // 6

        System.out.println(Operation.ADD.getClass());
        System.out.println(Operation.MULTIPLY.getClass());

        System.out.println(Operation.ADD.getClass() == Operation.MULTIPLY.getClass()); // false
    }

}
