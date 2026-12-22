package top.qwind.mykei.tool.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class SettingsRollbackTool implements KeiTool {
    private final SettingsManager manager;

    public SettingsRollbackTool(SettingsManager manager) {
        this.manager = manager;
    }

    @Override
    public String name() {
        return "settings.rollback";
    }

    @Override
    public String description() {
        return "Restore a previous options/Forge config/raw config backup created by settings.set or config.write. "
                + "Omit backupId to restore the latest backup.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject backupId = new JsonObject();
        backupId.addProperty("type", "string");
        backupId.addProperty("description", "Backup id; omit to restore the most recent backup");
        properties.add("backupId", backupId);
        schema.add("properties", properties);
        return schema;
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OPERATOR;
    }

    @Override
    public boolean requiresConfirmation() {
        return true;
    }

    @Override
    public String preview(JsonObject args) {
        String id = null;
        if (args != null && args.has("backupId")) {
            JsonElement element = args.get("backupId");
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                id = element.getAsString().trim();
            }
        }
        if (id == null || id.isBlank()) {
            return "Restore latest backup";
        }
        String text = "Restore backup " + id;
        return text.length() > 100 ? text.substring(0, 100) : text;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            String id = null;
            if (args != null && args.has("backupId") && !args.get("backupId").isJsonNull()) {
                JsonElement element = args.get("backupId");
                if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("Argument 'backupId' must be a string");
                }
                id = element.getAsString().trim();
            }
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            return ToolResult.ok(manager.rollback(id == null || id.isBlank() ? null : id));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
