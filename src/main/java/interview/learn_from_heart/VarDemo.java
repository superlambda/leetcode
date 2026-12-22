package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.Locale;

/**
 * 写法 A：var——局部变量静态类型推断，不是动态类型。
 * VarDemo
 */
public class VarDemo {
    public static void main(String[] args) {
        var names = new ArrayList<String>();
        names.add("Ada");
        names.add("Grace");
        for (var name : names) {
            System.out.println(name.toUpperCase(Locale.ROOT));
        }
    }

}
