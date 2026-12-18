package interview.learn_from_heart;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 写法 C：TypeRef——保留声明中的嵌套类型信息，而不是让对象凭空带上类型参数。
 * TypeRefDemo
 */
public class TypeRefDemo {
    abstract static class TypeRef<T> {
        Type type() {
            Type parent = getClass().getGenericSuperclass();
            if (!(parent instanceof ParameterizedType)) {
                throw new IllegalStateException("direct parameterized subclass required");
            }
            return ((ParameterizedType) parent).getActualTypeArguments()[0];
        }
    }
    public static void main(String[] args) {
        TypeRef<Map<String, List<Integer>>> type = 
        new TypeRef<Map<String, List<Integer>>>() {};
        System.out.println(type.type());
        System.out.println(new ArrayList<String>().getClass() == new ArrayList<Integer>().getClass()); // true
    }

}
