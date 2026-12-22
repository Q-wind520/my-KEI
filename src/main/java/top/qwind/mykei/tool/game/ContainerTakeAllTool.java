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

public final class ContainerTakeAllTool implements KeiTool {
    private final ContainerActions actions;
    public ContainerTakeAllTool(ContainerActions actions) { this.actions = actions; }
    @Override public String name() { return "container.take_all"; }
    @Override public String description() {
        return "Move as many items as possible from a reachable Container into the player's main inventory (slots 0-35) "
                + "in one call, merging into existing stacks and filling empty slots. Respects container slot rules.";
    }
    @Override public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        properties.add("pos", ContainerToolSupport.posProperty());
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("pos");
        schema.add("required", required);
        return schema;
    }
    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
    @Override public boolean requiresConfirmation() { return true; }
    @Override public String preview(JsonObject args) {
        try {
            BlockPos pos = ActionArgs.pos(args, "pos");
            return "Take all items from container " + ContainerToolSupport.posString(pos) + " into player inventory";
        } catch (RuntimeException e) {
            return "Invalid container.take_all arguments: " + e.getMessage();
        }
    }
    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }
    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            BlockPos pos = ActionArgs.pos(args, "pos");
            if (ctx != null && ctx.cancelled()) return ToolResult.error("Cancelled");
            return ToolResult.ok(actions.takeAll(pos));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
