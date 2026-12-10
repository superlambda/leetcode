package interview.learn_from_heart;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 写法 B：自定义不可变 key——同时实现防御性复制与 equals/hashCode。
 * ImmutableKeyDemo
 */
public class ImmutableKeyDemo {
    private  static final class AccountKey {
        private final String id;
        private final List<String> roles;

        private AccountKey(String id, List<String> roles) {
            this.id = Objects.requireNonNull(id);
            this.roles = Collections.unmodifiableList(new ArrayList<>(roles));
        }
        
        @Override 
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof AccountKey)) {
                return false;
            }
            AccountKey that = (AccountKey) other;
            return id.equals(that.id) && roles.equals(that.roles);
        }

        @Override 
        public int hashCode() {
            return Objects.hash(id, roles);
        }
    }

    public static void main(String[] args) {
        List<String> roles = new ArrayList<>(Arrays.asList("reader"));
        Map<AccountKey, String> cache = new HashMap<>();
        cache.put(new AccountKey("u1", roles), "cached");
        roles.add("admin");
        System.out.println(cache.get(new AccountKey("u1", Arrays.asList("reader"))));
    }
}
