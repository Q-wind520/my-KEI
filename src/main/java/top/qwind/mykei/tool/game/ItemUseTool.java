package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.world.InteractionHand;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.BlockActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ItemUseTool implements KeiTool {
    private final BlockActions actions;

    public ItemUseTool(BlockActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "item.use";
    }

    @Override
    public String description() {
        return "Use the currently held item in the air (main or offhand), e.g. throw an item or start using food/bow. "
                + "No view rotation; requires play permission.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject hand = new JsonObject();
        hand.addProperty("type", "string");
        hand.addProperty("description", "main (default) or offhand");
        properties.add("hand", hand);
        JsonObject holdTicks = new JsonObject();
        holdTicks.addProperty("type", "integer");
        holdTicks.addProperty("description", "Hold/use the item for this many server ticks (0-200, default 0)");
        properties.add("holdTicks", holdTicks);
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
            InteractionHand hand = ActionArgs.hand(args);
            int holdTicks = ActionArgs.intInRange(args, "holdTicks", 0, 200, 0);
            String handName = hand == InteractionHand.OFF_HAND ? "offhand" : "main";
            return holdTicks > 0
                    ? "Use held item (" + handName + ", holdTicks=" + holdTicks + ")"
                    : "Use held item (" + handName + ")";
        } catch (RuntimeException e) {
            return "Invalid item.use arguments: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            InteractionHand hand = ActionArgs.hand(args);
            int holdTicks = ActionArgs.intInRange(args, "holdTicks", 0, 200, 0);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            com.google.gson.JsonObject data = actions.useItem(hand, holdTicks,
                    ctx == null ? () -> false : ctx::cancelled);
            if (data != null && data.has("cancelled") && data.get("cancelled").getAsBoolean()) {
                return ToolResult.error("Cancelled");
            }
            if (data != null && data.has("aborted") && data.get("aborted").getAsBoolean()) {
                String reason = data.has("reason") ? data.get("reason").getAsString() : "Item use aborted";
                return ToolResult.error(reason == null || reason.isBlank() ? "Item use aborted" : reason);
            }
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
