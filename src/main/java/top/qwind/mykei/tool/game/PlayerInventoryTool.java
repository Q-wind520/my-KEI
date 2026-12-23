package top.qwind.mykei.tool.game;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import top.qwind.mykei.action.StorageActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class PlayerInventoryTool implements KeiTool {
    private final GameQueries queries;
    private final StorageActions storageActions;

    public PlayerInventoryTool(GameQueries queries) {
        this(queries, null);
    }

    public PlayerInventoryTool(GameQueries queries, StorageActions storageActions) {
        this.queries = queries;
        this.storageActions = storageActions;
    }

    @Override
    public String name() {
        return "player.inventory";
    }

    @Override
    public String description() {
        return "Read player inventory, armor, offhand and selected hotbar slot with item IDs, names and counts. "
                + "Also includes equipped Curios items and accessible storage summaries (backpacks, toolbelts, "
                + "trinkets, carried item inventories) when available; use storage.list for full storage ids.";
    }

    @Override
    public JsonObject inputSchema() {
        return ToolSupport.objectSchema();
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            JsonObject raw = queries.inventory();
            JsonObject inventory = raw == null ? new JsonObject() : raw.deepCopy();
            if (storageActions != null) {
                try {
                    JsonObject storage = storageActions.list();
                    if (storage != null) {
                        JsonElement storages = storage.get("storages");
                        if (storages != null) {
                            inventory.add("storages", storages.deepCopy());
                        }
                        JsonElement curios = storage.get("curios");
                        if (curios != null) {
                            inventory.add("curios", curios.deepCopy());
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            return ToolResult.ok(inventory);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
