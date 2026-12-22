package top.qwind.mykei.tool.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class SettingsSetTool implements KeiTool {
    private final SettingsManager manager;

    public SettingsSetTool(SettingsManager manager) {
        this.manager = manager;
    }

    @Override
    public String name() {
        return "settings.set";
    }

    @Override
    public String description() {
        return "Modify a Minecraft client option (see settings.get catalog for valid keys, types and ranges). "
                + "Backs up options.txt first and rolls back automatically on failure.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject key = new JsonObject();
        key.addProperty("type", "string");
        key.addProperty("description", "Option key from settings.get catalog, e.g. renderDistance or fov");
        properties.add("key", key);
        JsonObject value = new JsonObject();
        value.addProperty("description", "New value matching the option type in the catalog");
        properties.add("value", value);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("key");
        required.add("value");
        schema.add("required", required);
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
        String key = stringArg(args, "key");
        JsonElement value = args != null && args.has("value") ? args.get("value") : null;
        if (key == null || key.isBlank()) {
            return "Invalid settings.set: missing key";
        }
        key = key.trim();
        if (args == null || !args.has("value")) {
            return "Invalid settings.set: missing value";
        }
        try {
            String preview = manager.previewSet(key, value);
            return preview.length() > 500 ? preview.substring(0, 500) : preview;
        } catch (RuntimeException e) {
            return "Invalid settings.set: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            String key = stringArg(args, "key");
            if (key == null || key.isBlank()) {
                throw new IllegalArgumentException("Missing required argument: key");
            }
            if (args == null || !args.has("value")) {
                throw new IllegalArgumentException("Missing required argument: value");
            }
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            return ToolResult.ok(manager.setOption(key.trim(), args.get("value")));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static String stringArg(JsonObject args, String key) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return null;
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        return element.getAsString();
    }
}
