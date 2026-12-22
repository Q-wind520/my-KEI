package top.qwind.mykei.tool.game;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import top.qwind.mykei.action.PlayerActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class PlayerRotateTool implements KeiTool {
    private final PlayerActions actions;
    public PlayerRotateTool(PlayerActions actions) { this.actions = actions; }

    @Override public String name() { return "player.rotate"; }
    @Override public String description() {
        return "Set the player's view yaw and/or pitch in degrees (pitch -90 to 90). Omit one field to keep it.";
    }
    @Override public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject yaw = new JsonObject();
        yaw.addProperty("type", "number");
        yaw.addProperty("description", "Absolute yaw in degrees (0=south, 90=west, -90=east, ±180=north)");
        properties.add("yaw", yaw);
        JsonObject pitch = new JsonObject();
        pitch.addProperty("type", "number");
        pitch.addProperty("description", "Absolute pitch in degrees (-90=straight up, 90=straight down)");
        properties.add("pitch", pitch);
        schema.add("properties", properties);
        return schema;
    }
    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
    @Override public boolean requiresConfirmation() { return true; }
    @Override public String preview(JsonObject args) {
        try {
            Float yaw = optFloat(args, "yaw");
            Float pitch = optFloat(args, "pitch");
            if (yaw == null && pitch == null) throw new IllegalArgumentException("Provide yaw and/or pitch");
            return "Rotate view" + (yaw != null ? " yaw=" + yaw : "") + (pitch != null ? " pitch=" + pitch : "");
        } catch (RuntimeException e) {
            return "Invalid player.rotate arguments: " + e.getMessage();
        }
    }
    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }
    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            Float yaw = optFloat(args, "yaw");
            Float pitch = optFloat(args, "pitch");
            if (yaw == null && pitch == null) throw new IllegalArgumentException("Provide yaw and/or pitch");
            if (pitch != null && (pitch < -90f || pitch > 90f)) {
                throw new IllegalArgumentException("pitch must be between -90 and 90");
            }
            if (ctx != null && ctx.cancelled()) return ToolResult.error("Cancelled");
            return ToolResult.ok(actions.rotate(yaw, pitch));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
    private static Float optFloat(JsonObject args, String key) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) return null;
        JsonElement e = args.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        float v = e.getAsFloat();
        if (!Float.isFinite(v)) throw new IllegalArgumentException(key + " must be finite");
        return v;
    }
}
