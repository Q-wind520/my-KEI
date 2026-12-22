package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.world.InteractionHand;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.EntityActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class EntityInteractTool implements KeiTool {
    private final EntityActions actions;

    public EntityInteractTool(EntityActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "entity.interact";
    }

    @Override
    public String description() {
        return "Interact with a reachable entity by entityId (from world.scan) without turning the player's view. "
                + "Checks entity reach and line of sight; requires play permission.";
    }

    @Override
    public JsonObject inputSchema() {
        return EntityToolSchema.schema(true);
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
            int id = ActionArgs.requiredInt(args, "entityId", 0, Integer.MAX_VALUE);
            InteractionHand hand = ActionArgs.hand(args);
            return "Interact with entity #" + id + " (" + (hand == InteractionHand.OFF_HAND ? "offhand" : "main") + ")";
        } catch (RuntimeException e) {
            return "Invalid entity.interact arguments: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            int id = ActionArgs.requiredInt(args, "entityId", 0, Integer.MAX_VALUE);
            InteractionHand hand = ActionArgs.hand(args);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            return ToolResult.ok(actions.interact(id, hand));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
