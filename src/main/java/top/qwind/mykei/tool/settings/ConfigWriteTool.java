package top.qwind.mykei.tool.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ConfigWriteTool implements KeiTool {
    private final SettingsManager manager;
    private final RawConfigService raw;

    public ConfigWriteTool(SettingsManager manager, RawConfigService raw) {
        this.manager = manager;
        this.raw = raw;
    }

    @Override
    public String name() {
        return "config.write";
    }

    @Override
    public String description() {
        return "Write a Forge mod config value (mode=forge: mod/type/path/value) or a raw config file under config/ "
                + "(mode=raw: file/content). Backs up before writing; sensitive keys or files are rejected; "
                + "mykei-client.toml is protected. Restart/hot-reload behavior depends on the mod.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonArray modes = new JsonArray();
        modes.add("forge");
        modes.add("raw");
        JsonObject mode = new JsonObject();
        mode.addProperty("type", "string");
        mode.addProperty("description", "Write mode: forge (loaded Forge config value) or raw (replace config/ file)");
        mode.add("enum", modes);
        properties.add("mode", mode);
        properties.add("mod", stringProperty("Forge config mod id (forge mode)"));
        properties.add("type", stringProperty("Forge config type: client/common/server (forge mode, optional if unique)"));
        properties.add("path", stringProperty("Dotted config key path (forge mode)"));
        properties.add("value", anyProperty("New config value (forge mode)"));
        properties.add("file", stringProperty("Relative path under config/ (raw mode)"));
        properties.add("content", stringProperty("Full new file content (raw mode)"));
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("mode");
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
        String mode = stringArg(args, "mode");
        mode = mode == null ? null : mode.trim();
        if ("forge".equals(mode)) {
            String mod = stringArg(args, "mod");
            String path = stringArg(args, "path");
            JsonElement value = args != null && args.has("value") ? args.get("value") : null;
            if (mod == null || mod.isBlank() || path == null || path.isBlank() || value == null) {
                return "Invalid config.write: missing mod, path or value";
            }
            try {
                String preview = manager.previewModConfig(mod.trim(), stringArgOrEmpty(args, "type").trim(),
                        path.trim(), value);
                return preview.length() > 500 ? preview.substring(0, 500) : preview;
            } catch (RuntimeException e) {
                return "Invalid config.write: " + e.getMessage();
            }
        }
        if ("raw".equals(mode)) {
            String file = stringArg(args, "file");
            String content = stringArg(args, "content");
            if (file == null || file.isBlank() || content == null) {
                return "Invalid config.write: missing file or content";
            }
            return raw.previewWrite(file.trim(), content);
        }
        return "Invalid config.write: unknown or missing mode";
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            String mode = stringArg(args, "mode");
            if (mode == null || mode.isBlank()) {
                throw new IllegalArgumentException("Missing required argument: mode");
            }
            mode = mode.trim();
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            if ("forge".equals(mode)) {
                String mod = stringArg(args, "mod");
                String path = stringArg(args, "path");
                if (mod == null || mod.isBlank() || path == null || path.isBlank()) {
                    throw new IllegalArgumentException("Missing required arguments: mod and path (forge mode)");
                }
                if (args == null || !args.has("value")) {
                    throw new IllegalArgumentException("Missing required argument: value (forge mode)");
                }
                return ToolResult.ok(manager.setModConfig(mod.trim(), stringArgOrEmpty(args, "type").trim(),
                        path.trim(), args.get("value")));
            }
            if ("raw".equals(mode)) {
                String file = stringArg(args, "file");
                String content = stringArg(args, "content");
                if (file == null || file.isBlank() || content == null) {
                    throw new IllegalArgumentException("Missing required arguments: file and content (raw mode)");
                }
                return ToolResult.ok(manager.writeRaw(file.trim(), content));
            }
            throw new IllegalArgumentException("Unknown config.write mode: " + mode);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static JsonObject stringProperty(String description) {
        JsonObject property = new JsonObject();
        property.addProperty("type", "string");
        property.addProperty("description", description);
        return property;
    }

    private static JsonObject anyProperty(String description) {
        JsonObject property = new JsonObject();
        property.addProperty("description", description);
        return property;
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

    private static String stringArgOrEmpty(JsonObject args, String key) {
        String value = stringArg(args, key);
        return value == null ? "" : value;
    }
}
