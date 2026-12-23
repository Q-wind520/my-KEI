package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.StorageActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class StoragePutTool implements KeiTool {
    private final StorageActions actions;

    public StoragePutTool(StorageActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "storage.put";
    }

    @Override
    public String description() {
        return "Move items from a player inventory slot (0-40) into a storage container (backpack, toolbelt, "
                + "Curios slot, carried item inventory) without opening its GUI. Respects slot limits and "
                + "container/Curios validity rules.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = StorageToolSupport.schema("storage", "playerSlot", "storageSlot");
        JsonObject properties = schema.getAsJsonObject("properties");
        properties.add("storage", StorageToolSupport.stringProperty("Storage id from storage.list"));
        properties.add("playerSlot", StorageToolSupport.intProperty("Source player slot 0-40 (see player.inventory)",
                0, 40, Integer.MIN_VALUE));
        properties.add("storageSlot", StorageToolSupport.intProperty("Target storage slot (0-based)",
                0, 4096, Integer.MIN_VALUE));
        properties.add("count", StorageToolSupport.intProperty("Number of items 1-64 (default 64)",
                1, 64, 64));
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
            int playerSlot = ActionArgs.requiredInt(args, "playerSlot", 0, 40);
            int storageSlot = ActionArgs.requiredInt(args, "storageSlot", 0, 4096);
            int count = ActionArgs.intInRange(args, "count", 1, 64, 64);
            return "Put " + (count == 64 ? "up to 64" : String.valueOf(count))
                    + " from inventory slot " + playerSlot + " to storage " + storage
                    + " slot " + storageSlot;
        } catch (RuntimeException e) {
            return "Invalid storage.put arguments: " + e.getMessage();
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
            int playerSlot = ActionArgs.requiredInt(args, "playerSlot", 0, 40);
            int storageSlot = ActionArgs.requiredInt(args, "storageSlot", 0, 4096);
            int count = ActionArgs.intInRange(args, "count", 1, 64, 64);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            JsonObject result = actions.put(storage, playerSlot, storageSlot, count);
            return ToolResult.ok(result == null ? new JsonObject() : result);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
