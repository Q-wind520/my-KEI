package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.InventoryActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class InventorySelectTool implements KeiTool {
    private final InventoryActions actions;

    public InventorySelectTool(InventoryActions actions) {
        this.actions = actions;
    }

    @Override public String name() { return "inventory.select"; }

    @Override public String description() {
        return "Select a hotbar slot (0-8) without turning the view. Works in single-player and multiplayer.";
    }

    @Override public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject slot = new JsonObject();
        slot.addProperty("type", "integer");
        slot.addProperty("description", "Hotbar slot 0-8");
        properties.add("slot", slot);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("slot");
        schema.add("required", required);
        return schema;
    }

    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }

    @Override public boolean requiresConfirmation() { return true; }

    @Override public String preview(JsonObject args) {
        try {
            return "Select hotbar slot " + ActionArgs.requiredInt(args, "slot", 0, 8);
        } catch (RuntimeException e) {
            return "Invalid inventory.select arguments: " + e.getMessage();
        }
    }

    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }

    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            int slot = ActionArgs.requiredInt(args, "slot", 0, 8);
            if (ctx != null && ctx.cancelled()) return ToolResult.error("Cancelled");
            return ToolResult.ok(actions.select(slot));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
