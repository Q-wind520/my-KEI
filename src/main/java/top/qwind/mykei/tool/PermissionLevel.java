package top.qwind.mykei.tool;

import java.util.Optional;

public enum PermissionLevel {
    OBSERVE("observe"),
    PLAY("play"),
    OPERATOR("operator");

    private final String id;

    PermissionLevel(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Optional<PermissionLevel> fromId(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        for (PermissionLevel level : values()) {
            if (level.id.equals(raw)) {
                return Optional.of(level);
            }
        }
        return Optional.empty();
    }

    public static boolean isValidId(String raw) {
        return fromId(raw).isPresent();
    }

    public static PermissionLevel parseOrDefault(String raw, PermissionLevel fallback) {
        return fromId(raw).orElse(fallback);
    }
}
