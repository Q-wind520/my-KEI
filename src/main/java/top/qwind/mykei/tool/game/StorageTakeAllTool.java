package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.action.StorageActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class StorageTakeAllTool implements KeiTool {
    private final StorageActions actions;

    public StorageTakeAllTool(StorageActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "storage.take_all";
    }

    @Override
    public String description() {
        return "Move as many items as possible from a storage container into the player's main inventory "
                + "(slots 0-35) in one call, merging into existing stacks and filling empty slots.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = StorageToolSupport.schema("storage");
        schema.getAsJsonObject("properties").add("storage",
                StorageToolSupport.stringProperty("Storage id from storage.list"));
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
            return "Take all items from storage " + StorageToolSupport.storage(args)
                    + " into player main inventory";
        } catch (RuntimeException e) {
            return "Invalid storage.take_all arguments: " + e.getMessage();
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
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            JsonObject result = actions.takeAll(storage);
            return ToolResult.ok(result == null ? new JsonObject() : result);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
