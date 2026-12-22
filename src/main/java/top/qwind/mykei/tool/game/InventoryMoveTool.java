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

public final class InventoryMoveTool implements KeiTool {
    private final InventoryActions actions;

    public InventoryMoveTool(InventoryActions actions) {
        this.actions = actions;
    }

    @Override public String name() { return "inventory.move"; }

    @Override public String description() {
        return "Move, merge, split or swap items between player inventory slots (0-8 hotbar, 9-35 main, 36 helmet, "
                + "37 chest, 38 legs, 39 boots, 40 offhand) without turning the view.";
    }

    @Override public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        properties.add("fromSlot", intProp("Source slot 0-40"));
        properties.add("toSlot", intProp("Target slot 0-40"));
        JsonObject count = new JsonObject();
        count.addProperty("type", "integer");
        count.addProperty("description", "Number of items 1-64; omit for the whole stack");
        properties.add("count", count);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("fromSlot");
        required.add("toSlot");
        schema.add("required", required);
        return schema;
    }

    private static JsonObject intProp(String description) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "integer");
        o.addProperty("description", description);
        return o;
    }

    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }

    @Override public boolean requiresConfirmation() { return true; }

    @Override public String preview(JsonObject args) {
        try {
            int from = ActionArgs.requiredInt(args, "fromSlot", 0, 40);
            int to = ActionArgs.requiredInt(args, "toSlot", 0, 40);
            int count = ActionArgs.intInRange(args, "count", 1, 64, 0);
            return "Move " + (count == 0 ? "all" : String.valueOf(count)) + " from slot " + from + " to slot " + to;
        } catch (RuntimeException e) {
            return "Invalid inventory.move arguments: " + e.getMessage();
        }
    }

    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }

    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            int from = ActionArgs.requiredInt(args, "fromSlot", 0, 40);
            int to = ActionArgs.requiredInt(args, "toSlot", 0, 40);
            int count = ActionArgs.intInRange(args, "count", 1, 64, 0);
            if (ctx != null && ctx.cancelled()) return ToolResult.error("Cancelled");
            return ToolResult.ok(actions.move(from, to, count));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
