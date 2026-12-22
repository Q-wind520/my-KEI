package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.InputActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class InputTextTool implements KeiTool {
    private final InputActions actions;
    public InputTextTool(InputActions actions) { this.actions = actions; }
    @Override public String name() { return "input.text"; }
    @Override public String description() {
        return "Fallback GUI input: type text (1-256 chars) into the focused field on the currently open non-KEI screen.";
    }
    @Override public JsonObject inputSchema() { return InputToolSchema.textSchema(); }
    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
    @Override public boolean requiresConfirmation() { return true; }
    @Override public String preview(JsonObject args) {
        try {
            String text = ActionArgs.requiredString(args, "text", 256);
            return "Type text (" + text.length() + " chars)";
        } catch (RuntimeException e) { return "Invalid input.text arguments: " + e.getMessage(); }
    }
    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }
    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            String text = ActionArgs.requiredString(args, "text", 256);
            if (ctx != null && ctx.cancelled()) { actions.releaseAll(); return ToolResult.error("Cancelled"); }
            return ToolResult.ok(actions.typeText(text));
        } catch (Exception e) { actions.releaseAll(); return ToolResult.error(ToolSupport.errorMessage(e)); }
    }
}
