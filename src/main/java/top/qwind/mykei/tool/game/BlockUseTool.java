package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.BlockActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class BlockUseTool implements KeiTool {
    private final BlockActions actions;

    public BlockUseTool(BlockActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "block.use";
    }

    @Override
    public String description() {
        return "Use the held item on a block (place blocks, press buttons, use tools, open containers) at reachable "
                + "coordinates without turning the player's view. Checks reach and line of sight; requires play permission.";
    }

    @Override
    public JsonObject inputSchema() {
        return BlockToolSchema.blockUseSchema();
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
            Direction face = ActionArgs.direction(args, "face", null);
            InteractionHand hand = ActionArgs.hand(args);
            return "Use block at (" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ") face="
                    + (face == null ? "auto" : face.getName()) + " hand="
                    + (hand == InteractionHand.OFF_HAND ? "offhand" : "main");
        } catch (RuntimeException e) {
            return "Invalid block.use arguments: " + e.getMessage();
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
            Direction face = ActionArgs.direction(args, "face", null);
            InteractionHand hand = ActionArgs.hand(args);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            return ToolResult.ok(actions.use(pos, face, hand));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
