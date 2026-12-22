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

public final class ContainerReadTool implements KeiTool {
    private final ContainerActions actions;

    public ContainerReadTool(ContainerActions actions) {
        this.actions = actions;
    }

    @Override public String name() { return "container.read"; }

    @Override public String description() {
        return "Read the contents of a reachable Container block (chest, barrel, hopper, furnace, etc.) without "
                + "opening its GUI. Non-Container machines require the GUI fallback.";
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

    @Override public PermissionLevel permission() { return PermissionLevel.OBSERVE; }

    @Override public String preview(JsonObject args) {
        try {
            return "Read container at " + ContainerToolSupport.posString(ActionArgs.pos(args, "pos"));
        } catch (RuntimeException e) {
            return "Invalid container.read arguments: " + e.getMessage();
        }
    }

    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }

    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            BlockPos pos = ActionArgs.pos(args, "pos");
            if (ctx != null && ctx.cancelled()) return ToolResult.error("Cancelled");
            return ToolResult.ok(actions.read(pos));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
