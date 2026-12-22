package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.InputActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class InputMouseMoveTool implements KeiTool {
    private final InputActions actions;
    public InputMouseMoveTool(InputActions actions) { this.actions = actions; }
    @Override public String name() { return "input.mouse_move"; }
    @Override public String description() {
        return "Fallback GUI input: move the virtual cursor on the currently open non-KEI screen to (x,y).";
    }
    @Override public JsonObject inputSchema() { return InputToolSchema.moveSchema(); }
    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
    @Override public boolean requiresConfirmation() { return true; }
    @Override public String preview(JsonObject args) {
        try {
            return "Move cursor to (" + ActionArgs.requiredInt(args, "x", -10000, 10000) + ","
                    + ActionArgs.requiredInt(args, "y", -10000, 10000) + ") on current screen";
        } catch (RuntimeException e) { return "Invalid input.mouse_move arguments: " + e.getMessage(); }
    }
    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }
    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            int x = ActionArgs.requiredInt(args, "x", -10000, 10000);
            int y = ActionArgs.requiredInt(args, "y", -10000, 10000);
            if (ctx != null && ctx.cancelled()) { actions.releaseAll(); return ToolResult.error("Cancelled"); }
            return ToolResult.ok(actions.mouseMove(x, y));
        } catch (Exception e) { actions.releaseAll(); return ToolResult.error(ToolSupport.errorMessage(e)); }
    }
}
