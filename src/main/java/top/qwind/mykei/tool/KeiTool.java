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

    ToolResult execute(JsonObject args) throws Exception;
}
