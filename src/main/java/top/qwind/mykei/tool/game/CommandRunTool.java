package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class CommandRunTool implements KeiTool {
    private final CommandExecutor executor;

    public CommandRunTool(CommandExecutor executor) {
        this.executor = executor;
    }

    @Override
    public String name() {
        return "command.run";
    }

    @Override
    public String description() {
        return "Run any server command in the private single-player integrated server with permission level 4. "
                + "Returns the command result and captured output. Operator permission; confirmed on every call.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject command = new JsonObject();
        command.addProperty("type", "string");
        command.addProperty("description", "Server command to execute (with or without leading /)");
        properties.add("command", command);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("command");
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
        String raw = null;
        try {
            if (args != null && args.has("command") && args.get("command").isJsonPrimitive()
                    && args.get("command").getAsJsonPrimitive().isString()) {
                raw = args.get("command").getAsString();
            }
        } catch (RuntimeException ignored) {
        }
        String text;
        try {
            text = "Run command: /" + CommandText.normalize(raw);
        } catch (RuntimeException e) {
            text = "Run command: " + (raw == null ? "<invalid>" : raw);
        }
        return text.length() > 500 ? text.substring(0, 500) : text;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            if (args == null || !args.has("command")) {
                throw new IllegalArgumentException("Missing required argument: command");
            }
            JsonElement element = args.get("command");
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Argument 'command' must be a string");
            }
            String normalized = CommandText.normalize(element.getAsString());
            if (ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            return ToolResult.ok(executor.run(normalized));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
