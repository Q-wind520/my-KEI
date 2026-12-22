package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.ChatActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ChatSendTool implements KeiTool {
    private final ChatActions actions;

    public ChatSendTool(ChatActions actions) {
        this.actions = actions;
    }

    @Override public String name() { return "chat.send"; }

    @Override public String description() {
        return "Send a normal chat message as the player. Use command.run for slash commands. Works in single-player and multiplayer.";
    }

    @Override public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject message = new JsonObject();
        message.addProperty("type", "string");
        message.addProperty("description", "Chat message (1-256 chars)");
        properties.add("message", message);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("message");
        schema.add("required", required);
        return schema;
    }

    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }

    @Override public boolean requiresConfirmation() { return true; }

    @Override public String preview(JsonObject args) {
        try {
            String text = "Send chat: " + ActionArgs.requiredString(args, "message", 256);
            return text.length() > 100 ? text.substring(0, 100) + "..." : text;
        } catch (RuntimeException e) {
            return "Invalid chat.send arguments: " + e.getMessage();
        }
    }

    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }

    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            String message = ActionArgs.requiredString(args, "message", 256);
            if (ctx != null && ctx.cancelled()) return ToolResult.error("Cancelled");
            return ToolResult.ok(actions.send(message));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
