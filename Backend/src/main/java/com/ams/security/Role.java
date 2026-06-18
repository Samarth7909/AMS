package com.ams.security;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

public enum Role {
    USER("user", 10),
    MANAGER("manager", 20),
    IT("it", 30),
    ADMIN("admin", 50),
    SUPER_ADMIN("super-admin", 50);

    private final String value;
    private final int rank;

    Role(String value, int rank) { this.value = value; this.rank = rank; }

    public String getValue() { return value; }
    public int getRank() { return rank; }

    public static Role of(String value) {
        return Arrays.stream(values()).filter(r -> r.value.equals(value)).findFirst().orElse(USER);
    }

    public static boolean allows(String currentRole, String... required) {
        int current = of(currentRole).rank;
        for (String r : required) { if (current >= of(r).rank) return true; }
        return required.length == 0;
    }

    public static List<String> all() {
        return Arrays.stream(values()).map(Role::getValue).toList();
    }

    public static boolean valid(String role) {
        return Arrays.stream(values()).anyMatch(r -> r.value.equals(role));
    }

    // Spring Security role name (ROLE_ prefix)
    public String authority() { return "ROLE_" + name(); }
}
