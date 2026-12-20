package interview.learn_from_heart;

/**
 * 写法 C：枚举单例——身份与序列化协议由语言/平台支持。
 * EnumSingletonDemo
 */
public class EnumSingletonDemo {
    // enum Service {
	// 	INSTANCE;

	// 	String nameOfService() {
	// 		return "billing";
	// 	}
	// }

	// public static void main(String[] args) {
	// 	System.out.println(Service.INSTANCE.nameOfService());
	// 	System.out.println(Service.INSTANCE == Service.valueOf("INSTANCE")); // true
	// }
    enum Service {
        INSTANCE;
        String nameOfService() {
            return "billing";
        }
    }
    public static void main(String[] args) {
        System.out.println(Service.INSTANCE.nameOfService());
        System.out.println(Service.INSTANCE == Service.valueOf("INSTANCE")); // true
    }

}
