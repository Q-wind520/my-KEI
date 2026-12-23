package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.StorageActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class StorageReadTool implements KeiTool {
    private final StorageActions actions;

    public StorageReadTool(StorageActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "storage.read";
    }

    @Override
    public String description() {
        return "Read non-empty item slots from a storage id returned by storage.list or player.inventory "
                + "(for example a backpack, toolbelt, Curios slot group or carried item inventory). Supports "
                + "offset/limit paging.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = StorageToolSupport.schema("storage");
        JsonObject properties = schema.getAsJsonObject("properties");
        properties.add("storage", StorageToolSupport.stringProperty("Storage id from storage.list"));
        properties.add("offset", StorageToolSupport.intProperty("Entry offset (default 0)", 0, Integer.MAX_VALUE, 0));
        properties.add("limit", StorageToolSupport.intProperty("Maximum entries to return (1-128, default 64)",
                1, 128, 64));
        return schema;
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public String preview(JsonObject args) {
        try {
            return "Read storage " + StorageToolSupport.storage(args);
        } catch (RuntimeException e) {
            return "Invalid storage.read arguments: " + e.getMessage();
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
            int offset = ActionArgs.intInRange(args, "offset", 0, Integer.MAX_VALUE, 0);
            int limit = ActionArgs.intInRange(args, "limit", 1, 128, 64);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            JsonObject result = actions.read(storage, offset, limit);
            return ToolResult.ok(result == null ? new JsonObject() : result);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
