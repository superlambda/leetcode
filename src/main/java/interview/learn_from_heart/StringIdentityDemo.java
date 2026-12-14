package interview.learn_from_heart;

public class StringIdentityDemo {
    public static void main(String[] args) {
        String literal = "java";
        String constructed = new String("java");
        String concatenated = new String("ja") + new String("va");
        String build = new StringBuilder().append("ja").append("va").toString();
        System.out.println(literal == "ja" + "va"); // true，编译期常量
        System.out.println(literal == constructed); // fase
        System.out.println(literal == concatenated); // fase
        System.out.println(literal.equals(build)); // true
        System.out.println(literal == constructed.intern()); // true
        System.out.println(literal == concatenated.intern()); // true
    }
}
