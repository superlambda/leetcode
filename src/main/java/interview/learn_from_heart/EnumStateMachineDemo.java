package interview.learn_from_heart;

import java.util.EnumMap;
import java.util.EnumSet;

/**
 * 写法 C：EnumMap + EnumSet——表达有限状态的合法迁移。
 * EnumStateMachineDemo
 */
public class EnumStateMachineDemo {
    enum Status {
        NEW, PAID, SHIPPED, CANCELLED
    }

    static Status move(Status from, Status to, EnumMap<Status, EnumSet<Status>> allowed) {
        if (!allowed.get(from).contains(to)) {
            throw new IllegalStateException(from + " - >" + to);
        }
        return to;
    }

    public static void main(String[] args) {
        EnumMap<Status, EnumSet<Status>> allowed = new EnumMap<>(Status.class);

        for (Status status : Status.values()) {
            allowed.put(status, EnumSet.noneOf(Status.class));
        }
        allowed.put(Status.NEW, EnumSet.of(Status.PAID, Status.CANCELLED));
        allowed.put(Status.PAID, EnumSet.of(Status.SHIPPED, Status.CANCELLED));
        Status status = move(Status.NEW, Status.PAID, allowed);
        System.out.println(move(status, Status.SHIPPED, allowed)); // SHIPPED
        // 这只验证迁移关系，不提供数据库并发控制；两笔并发请求仍需版本号、条件更新或事务保证。
    }

}
