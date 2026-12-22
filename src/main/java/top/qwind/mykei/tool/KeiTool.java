package top.qwind.mykei.tool;

import com.google.gson.JsonObject;

public interface KeiTool {
    String name();

    String description();

    JsonObject inputSchema();

    PermissionLevel permission();

    default boolean requiresConfirmation() {
        return false;
    }

    default boolean alwaysConfirm() {
        return false;
    }

    default boolean mutating() {
        return requiresConfirmation() && !alwaysConfirm();
    }

    default String preview(JsonObject args) {
        String text = "Run " + name() + " with " + (args == null ? "{}" : args.toString());
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }

    default ToolResult execute(JsonObject args, ToolContext ctx) throws Exception {
        return execute(args);
    }

    ToolResult execute(JsonObject args) throws Exception;
}
