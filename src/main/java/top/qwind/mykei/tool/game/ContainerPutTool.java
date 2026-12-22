package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.ContainerActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ContainerPutTool implements KeiTool {
    private final ContainerActions actions;

    public ContainerPutTool(ContainerActions actions) {
        this.actions = actions;
    }

    @Override public String name() { return "container.put"; }

    @Override public String description() {
        return "Put items from a player inventory slot into a reachable Container block without opening its GUI. "
                + "Respects container slot rules and stack limits.";
    }

    @Override public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        properties.add("pos", ContainerToolSupport.posProperty());
        properties.add("playerSlot", ContainerToolSupport.intProperty("Source player slot 0-40 (see player.inventory)"));
        properties.add("containerSlot", ContainerToolSupport.intProperty("Target container slot index (0-based)"));
        JsonObject count = new JsonObject();
        count.addProperty("type", "integer");
        count.addProperty("description", "Number of items 1-64 (default 64)");
        properties.add("count", count);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("pos");
        required.add("playerSlot");
        required.add("containerSlot");
        schema.add("required", required);
        return schema;
    }

    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }

    @Override public boolean requiresConfirmation() { return true; }

    @Override public String preview(JsonObject args) {
        try {
            BlockPos pos = ActionArgs.pos(args, "pos");
            int playerSlot = ActionArgs.requiredInt(args, "playerSlot", 0, 40);
            int containerSlot = ActionArgs.requiredInt(args, "containerSlot", 0, 1024);
            int count = ActionArgs.intInRange(args, "count", 1, 64, 64);
            return "Put " + (count == 64 ? "up to 64" : String.valueOf(count)) + " from inventory slot " + playerSlot
                    + " to container " + ContainerToolSupport.posString(pos) + " slot " + containerSlot;
        } catch (RuntimeException e) {
            return "Invalid container.put arguments: " + e.getMessage();
        }
    }

    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }

    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            BlockPos pos = ActionArgs.pos(args, "pos");
            int playerSlot = ActionArgs.requiredInt(args, "playerSlot", 0, 40);
            int containerSlot = ActionArgs.requiredInt(args, "containerSlot", 0, 1024);
            int count = ActionArgs.intInRange(args, "count", 1, 64, 64);
            if (ctx != null && ctx.cancelled()) return ToolResult.error("Cancelled");
            return ToolResult.ok(actions.put(pos, playerSlot, containerSlot, count));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
