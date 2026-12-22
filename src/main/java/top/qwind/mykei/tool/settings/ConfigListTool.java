package top.qwind.mykei.tool.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ConfigListTool implements KeiTool {
    private final ForgeConfigAccess forge;

    public ConfigListTool(ForgeConfigAccess forge) {
        this.forge = forge;
    }

    @Override
    public String name() {
        return "config.list";
    }

    @Override
    public String description() {
        return "List loaded Forge mod configs and their values (sensitive keys redacted) with optional mod/type filter.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject mod = new JsonObject();
        mod.addProperty("type", "string");
        mod.addProperty("description", "Filter by mod id");
        properties.add("mod", mod);
        JsonObject type = new JsonObject();
        type.addProperty("type", "string");
        type.addProperty("description", "Filter by config type: client, common or server");
        properties.add("type", type);
        schema.add("properties", properties);
        return schema;
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            String mod = optionalString(args, "mod");
            String type = optionalString(args, "type");
            JsonArray all = forge.list();
            if ((mod == null || mod.isBlank()) && (type == null || type.isBlank())) {
                return ToolResult.ok(all);
            }
            JsonArray filtered = new JsonArray();
            if (all != null) {
                for (JsonElement element : all) {
                    if (element == null || !element.isJsonObject()) {
                        continue;
                    }
                    JsonObject config = element.getAsJsonObject();
                    String modId = config.has("mod") ? config.get("mod").getAsString() : "";
                    String configType = config.has("type") ? config.get("type").getAsString() : "";
                    if (mod != null && !mod.isBlank() && !modId.equalsIgnoreCase(mod.trim())) {
                        continue;
                    }
                    if (type != null && !type.isBlank() && !configType.equalsIgnoreCase(type.trim())) {
                        continue;
                    }
                    filtered.add(config);
                }
            }
            return ToolResult.ok(filtered);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        return execute(args);
    }

    private static String optionalString(JsonObject args, String key) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return null;
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be a string");
        }
        return element.getAsString();
    }
}
