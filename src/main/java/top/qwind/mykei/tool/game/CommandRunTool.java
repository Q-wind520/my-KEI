package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class CommandRunTool implements KeiTool {
    public static final int MAX_BATCH_COMMANDS = 16;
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
        return "Run one or more server commands in the private single-player integrated server with permission level 4. "
                + "Use 'command' for one command or 'commands' (array, up to 16) to execute a batch after one confirmation. "
                + "Returns command results and captured output. Operator permission; confirmed on every call.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject command = new JsonObject();
        command.addProperty("type", "string");
        command.addProperty("description", "Single server command to execute (with or without leading /)");
        properties.add("command", command);
        JsonObject commands = new JsonObject();
        commands.addProperty("type", "array");
        commands.addProperty("description", "Batch of server commands (1-16) executed sequentially after one confirmation");
        JsonObject items = new JsonObject();
        items.addProperty("type", "string");
        commands.add("items", items);
        properties.add("commands", commands);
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
        boolean single = args != null && args.has("command") && !args.has("commands");
        try {
            List<String> commands = parseCommands(args);
            if (commands.size() == 1 && single) {
                String text = "Run command: /" + commands.get(0);
                return text.length() > 500 ? text.substring(0, 500) : text;
            }
            StringBuilder text = new StringBuilder("Run ").append(commands.size()).append(" commands:");
            for (String command : commands) {
                text.append("\n/").append(command);
            }
            return text.length() > 500 ? text.substring(0, 500) : text.toString();
        } catch (RuntimeException e) {
            if (single) {
                String raw = null;
                try {
                    if (args.get("command").isJsonPrimitive() && args.get("command").getAsJsonPrimitive().isString()) {
                        raw = args.get("command").getAsString();
                    }
                } catch (RuntimeException ignored) {
                }
                String text = "Run command: " + (raw == null ? "<invalid>" : raw);
                return text.length() > 500 ? text.substring(0, 500) : text;
            }
            return "Invalid command.run arguments: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            List<String> commands = parseCommands(args);
            if (ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            if (commands.size() == 1) {
                return ToolResult.ok(executor.run(commands.get(0)));
            }
            return ToolResult.ok(executor.runAll(commands));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static List<String> parseCommands(JsonObject args) {
        if (args == null) {
            throw new IllegalArgumentException("Missing required argument: command or commands");
        }
        boolean hasSingle = args.has("command") && !args.get("command").isJsonNull();
        boolean hasBatch = args.has("commands") && !args.get("commands").isJsonNull();
        if (hasSingle && hasBatch) {
            throw new IllegalArgumentException("Provide either 'command' or 'commands', not both");
        }
        if (!hasSingle && !hasBatch) {
            throw new IllegalArgumentException("Missing required argument: command or commands");
        }
        List<String> result = new ArrayList<>();
        if (hasSingle) {
            JsonElement element = args.get("command");
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Argument 'command' must be a string");
            }
            result.add(CommandText.normalize(element.getAsString()));
            return result;
        }
        JsonElement element = args.get("commands");
        if (!element.isJsonArray()) {
            throw new IllegalArgumentException("Argument 'commands' must be an array of strings");
        }
        JsonArray array = element.getAsJsonArray();
        if (array.size() < 1 || array.size() > MAX_BATCH_COMMANDS) {
            throw new IllegalArgumentException("Argument 'commands' must contain 1 to " + MAX_BATCH_COMMANDS + " commands");
        }
        for (JsonElement item : array) {
            if (item == null || !item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Every item in 'commands' must be a string");
            }
            result.add(CommandText.normalize(item.getAsString()));
        }
        return result;
    }
}
