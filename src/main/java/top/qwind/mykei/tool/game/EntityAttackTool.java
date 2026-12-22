package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import net.minecraft.world.InteractionHand;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.EntityActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class EntityAttackTool implements KeiTool {
    private final EntityActions actions;

    public EntityAttackTool(EntityActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "entity.attack";
    }

    @Override
    public String description() {
        return "Attack a reachable entity by entityId (from world.scan) without turning the player's view. "
                + "Respects entity reach, line of sight and vanilla attack cooldown; requires play permission.";
    }

    @Override
    public JsonObject inputSchema() {
        return EntityToolSchema.schema(false);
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
            return "Attack entity #" + id;
        } catch (RuntimeException e) {
            return "Invalid entity.attack arguments: " + e.getMessage();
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
            return ToolResult.ok(actions.attack(id, hand));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
