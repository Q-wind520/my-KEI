package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.InventoryActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class InventoryCraftTool implements KeiTool {
    private final InventoryActions actions;

    public InventoryCraftTool(InventoryActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "inventory.craft";
    }

    @Override
    public String description() {
        return "Craft an item directly from the player's inventory using real crafting recipes, without opening a "
                + "crafting table GUI. Prefer item IDs or recipeId from recipes.lookup. 2x2 recipes work anywhere; "
                + "3x3 recipes automatically use a crafting table within 4 blocks (or tablePos) and fail with a "
                + "clear message when none is nearby. Consumes ingredients, applies tool/container remainders and "
                + "adds the output to the main inventory.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject item = new JsonObject();
        item.addProperty("type", "string");
        item.addProperty("description", "Target output item ID (or recipe ID/display name); preferred exact ID");
        properties.add("item", item);
        JsonObject recipeId = new JsonObject();
        recipeId.addProperty("type", "string");
        recipeId.addProperty("description", "Optional exact recipe ID from recipes.lookup; takes priority over item");
        properties.add("recipeId", recipeId);
        JsonObject count = new JsonObject();
        count.addProperty("type", "integer");
        count.addProperty("minimum", 1);
        count.addProperty("maximum", 64);
        count.addProperty("default", 1);
        count.addProperty("description", "Desired output item count (rounded up to whole crafts, 1-64)");
        properties.add("count", count);
        properties.add("tablePos", BlockToolSchema.posProperty());
        schema.add("properties", properties);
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
            String recipeId = optionalString(args, "recipeId").trim();
            String item = optionalString(args, "item").trim();
            if (recipeId.isEmpty() && item.isEmpty()) {
                throw new IllegalArgumentException("item or recipeId is required");
            }
            int count = ActionArgs.intInRange(args, "count", 1, 64, 1);
            BlockPos tablePos = optionalPos(args);
            String target = !recipeId.isEmpty() ? "recipe " + recipeId : item;
            return "Craft " + count + "x " + target + (tablePos != null
                    ? " at (" + tablePos.getX() + "," + tablePos.getY() + "," + tablePos.getZ() + ")"
                    : " (3x3 uses nearby crafting table)");
        } catch (RuntimeException e) {
            return "Invalid inventory.craft arguments: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            String recipeId = optionalString(args, "recipeId").trim();
            String item = optionalString(args, "item").trim();
            if (recipeId.isEmpty() && item.isEmpty()) {
                return ToolResult.error("item or recipeId is required");
            }
            int count = ActionArgs.intInRange(args, "count", 1, 64, 1);
            BlockPos tablePos = optionalPos(args);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            JsonObject result = actions.craft(recipeId.isEmpty() ? null : recipeId,
                    item.isEmpty() ? null : item, count, tablePos);
            return ToolResult.ok(result == null ? new JsonObject() : result);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static String optionalString(JsonObject args, String key) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return "";
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be a string");
        }
        return element.getAsString();
    }

    private static BlockPos optionalPos(JsonObject args) {
        if (args == null || !args.has("tablePos") || args.get("tablePos").isJsonNull()) {
            return null;
        }
        return ActionArgs.pos(args, "tablePos");
    }
}
