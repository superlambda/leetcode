package interview.learn_from_heart;

import java.util.Objects;

/**
 * 写法 D：sealed + instanceof 模式——Java 17 的正式写法。
 * 
 * SealedInstanceofDemo
 */
public class SealedInstanceofDemo {
    sealed interface Expr permits Num, Add {
    }

    record Num(int value) implements Expr {
    }

    record Add(Expr left, Expr right) implements Expr {
    }

    static int eval(Expr expression) {
        Objects.requireNonNull(expression);
        if (expression instanceof Num number) {
            return number.value();
        }
        if (expression instanceof Add addition) {
            return eval(addition.left()) + eval(addition.right());
        }
        throw new IllegalStateException("unhandled expression");
    }

    public static void main(String[] args) {
        System.out.println(eval(new Add(new Num(1), new Num(2))));
    }

}
