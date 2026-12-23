package interview.learn_from_heart;

/**
 * 写法 D：稳定外部 code——不要持久化 ordinal。
 * 
 * EnumCodeDemo
 */
public class EnumCodeDemo {
    enum PaymentStatus {
        CREATED("N"), SETTLED("S");

        private final String code;

        PaymentStatus(String code) {
            this.code = code;
        }

        static PaymentStatus fromCode(String code) {
            for (PaymentStatus status : values()) {
                if (status.code.equals(code)) {
                    return status;
                }
            }
            throw new IllegalArgumentException("unknown status: " + code);
        }
    }

    public static void main(String[] args) {
        System.out.println(PaymentStatus.fromCode("S"));
    }

}
