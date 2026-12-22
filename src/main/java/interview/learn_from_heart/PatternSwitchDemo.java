package interview.learn_from_heart;

/**
 * 写法 E：record pattern + switch 模式匹配——Java 21 正式写法，无 preview。
 * 
 * PatternSwitchDemo
 */
public class PatternSwitchDemo {
    sealed interface Expr permits Num, Add {
    }

    record Num(int value) implements Expr {
    }

    record Add(Expr left, Expr right) implements Expr {
    }

    // record Multiply(Expr left, Expr right) implements Expr {}
    
    static int eval(Expr expression) {
        return switch (expression) {
            case null -> throw new IllegalArgumentException("null expression");
            case Num(int value) -> value;
            case Add(Expr left, Expr right) -> eval(left) + eval(right);
        };
    }

    public static void main(String[] args) {
		System.out.println(eval(new Add(new Num(1), new Num(2)))); // 3
	}
    

}
