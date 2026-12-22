package top.qwind.mykei.tool.game;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.BlockActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class BlockMineTool implements KeiTool {
    private final BlockActions actions;

    public BlockMineTool(BlockActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "block.mine";
    }

    @Override
    public String description() {
        return "Mine a reachable block over time using vanilla breaking rules (hardness, tool, durability, drops) "
                + "without changing the player's view. Cancellable; requires play permission.";
    }

    @Override
    public JsonObject inputSchema() {
        return BlockToolSchema.blockMineSchema();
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
            return "Mine block at (" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")";
        } catch (RuntimeException e) {
            return "Invalid block.mine arguments: " + e.getMessage();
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
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            JsonObject data = actions.mine(pos, ctx == null ? () -> false : ctx::cancelled);
            if (data != null) {
                if (bool(data, "cancelled")) {
                    return ToolResult.error("Cancelled");
                }
                if (bool(data, "timedOut") || !bool(data, "broken")) {
                    return ToolResult.error("Mining timed out");
                }
            }
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static boolean bool(JsonObject data, String key) {
        if (data == null || !data.has(key) || data.get(key).isJsonNull()) {
            return false;
        }
        JsonElement element = data.get(key);
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean() && element.getAsBoolean();
    }
}
