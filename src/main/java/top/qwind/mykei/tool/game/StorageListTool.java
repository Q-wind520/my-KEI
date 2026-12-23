package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.action.StorageActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

public final class StorageListTool implements KeiTool {
    private final StorageActions actions;

    public StorageListTool(StorageActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "storage.list";
    }

    @Override
    public String description() {
        return "List all accessible storage containers for the player: Curios equipment slots (including trinkets, "
                + "backpacks and belts), Sophisticated Backpacks contents, ToolBelt contents and other carried "
                + "items exposing an item handler. Returns summaries with stable storage ids, used slot counts and "
                + "the currently equipped Curios items. Read-only.";
    }

    @Override
    public JsonObject inputSchema() {
        return StorageToolSupport.schema();
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            JsonObject result = actions.list();
            return ToolResult.ok(result == null ? new JsonObject() : result);
        } catch (Exception e) {
            return ToolResult.error(top.qwind.mykei.tool.ToolSupport.errorMessage(e));
        }
    }
}
