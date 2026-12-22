package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.ContainerActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ContainerPutAllTool implements KeiTool {
    private final ContainerActions actions;
    public ContainerPutAllTool(ContainerActions actions) { this.actions = actions; }
    @Override public String name() { return "container.put_all"; }
    @Override public String description() {
        return "Move all matching items from the player's main inventory (slots 0-35) into a reachable Container in one "
                + "call. Specify itemId (e.g. minecraft:dirt) or omit it to use the item in the main hand.";
    }
    @Override public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        properties.add("pos", ContainerToolSupport.posProperty());
        JsonObject itemId = new JsonObject();
        itemId.addProperty("type", "string");
        itemId.addProperty("description", "Item id to move (e.g. minecraft:dirt); omit to use the main-hand item");
        properties.add("itemId", itemId);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("pos");
        schema.add("required", required);
        return schema;
    }
    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
    @Override public boolean requiresConfirmation() { return true; }
    @Override public String preview(JsonObject args) {
        try {
            BlockPos pos = ActionArgs.pos(args, "pos");
            String itemId = optionalString(args, "itemId");
            return "Put all " + (itemId == null || itemId.isBlank() ? "main-hand items" : itemId)
                    + " from inventory into container " + ContainerToolSupport.posString(pos);
        } catch (RuntimeException e) {
            return "Invalid container.put_all arguments: " + e.getMessage();
        }
    }
    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }
    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            BlockPos pos = ActionArgs.pos(args, "pos");
            String itemId = optionalString(args, "itemId");
            if (ctx != null && ctx.cancelled()) return ToolResult.error("Cancelled");
            return ToolResult.ok(actions.putAll(pos, itemId));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
    private static String optionalString(JsonObject args, String key) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) return null;
        JsonElement e = args.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be a string");
        }
        return e.getAsString();
    }
}
