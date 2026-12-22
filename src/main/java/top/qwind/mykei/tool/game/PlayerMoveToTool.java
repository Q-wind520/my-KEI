package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.PlayerActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class PlayerMoveToTool implements KeiTool {
    private final PlayerActions actions;

    public PlayerMoveToTool(PlayerActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "player.move_to";
    }

    @Override
    public String description() {
        return "Walk/move the player to stand in the target block position (feet block coordinates; horizontal center). "
                + "Pathfinding requires solid ground and clearance; maxDistance default 32, up to 64. Does not change yaw/pitch.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        properties.add("pos", BlockToolSchema.posProperty());
        JsonObject maxDistance = new JsonObject();
        maxDistance.addProperty("type", "integer");
        maxDistance.addProperty("minimum", 1);
        maxDistance.addProperty("maximum", 64);
        maxDistance.addProperty("description", "Maximum movement distance in blocks (default 32)");
        properties.add("maxDistance", maxDistance);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("pos");
        schema.add("required", required);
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
            BlockPos pos = ActionArgs.pos(args, "pos");
            int max = ActionArgs.intInRange(args, "maxDistance", 1, 64, 32);
            return "Move player to block (" + pos.getX() + "," + pos.getY() + "," + pos.getZ()
                    + ") maxDistance=" + max;
        } catch (RuntimeException e) {
            return "Invalid player.move_to arguments: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            BlockPos pos = ActionArgs.pos(args, "pos");
            int max = ActionArgs.intInRange(args, "maxDistance", 1, 64, 32);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            return ToolResult.ok(actions.moveTo(pos, max, ctx == null ? () -> false : ctx::cancelled));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
