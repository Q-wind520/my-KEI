package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.action.StorageActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class StoragePutAllTool implements KeiTool {
    private final StorageActions actions;

    public StoragePutAllTool(StorageActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "storage.put_all";
    }

    @Override
    public String description() {
        return "Move all matching items from the player's main inventory into a storage container in one call. "
                + "Pass itemId to choose the item, or omit it to use the item in the main hand.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = StorageToolSupport.schema("storage");
        JsonObject properties = schema.getAsJsonObject("properties");
        properties.add("storage", StorageToolSupport.stringProperty("Storage id from storage.list"));
        properties.add("itemId", StorageToolSupport.stringProperty(
                "Optional item ID to move (default: main hand item)"));
        return schema;
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.PLAY;
    }

    @Override
    public boolean requiresConfirmation() {
        return true;
    }

    @Override
    public String preview(JsonObject args) {
        try {
            String storage = StorageToolSupport.storage(args);
            String itemId = ToolSupport.stringArg(args, "itemId", "").trim();
            return "Put all " + (itemId.isEmpty() ? "held item" : itemId)
                    + " from player inventory into storage " + storage;
        } catch (RuntimeException e) {
            return "Invalid storage.put_all arguments: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            String storage = StorageToolSupport.storage(args);
            String itemId = ToolSupport.stringArg(args, "itemId", "").trim();
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            JsonObject result = actions.putAll(storage, itemId.isEmpty() ? null : itemId);
            return ToolResult.ok(result == null ? new JsonObject() : result);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
