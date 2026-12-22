package top.qwind.mykei.tool.game;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.InputActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class InputScrollTool implements KeiTool {
    private final InputActions actions;
    public InputScrollTool(InputActions actions) { this.actions = actions; }
    @Override public String name() { return "input.scroll"; }
    @Override public String description() {
        return "Fallback GUI input: scroll the mouse wheel at (x,y) on the currently open non-KEI screen.";
    }
    @Override public JsonObject inputSchema() { return InputToolSchema.scrollSchema(); }
    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
    @Override public boolean requiresConfirmation() { return true; }
    private static double delta(JsonObject args) {
        if (args == null || !args.has("delta") || args.get("delta").isJsonNull())
            throw new IllegalArgumentException("Missing required argument: delta");
        JsonElement element = args.get("delta");
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("delta must be a number");
        double value = element.getAsDouble();
        if (!Double.isFinite(value)) throw new IllegalArgumentException("delta must be finite");
        return value;
    }
    @Override public String preview(JsonObject args) {
        try {
            int x = ActionArgs.requiredInt(args, "x", -10000, 10000);
            int y = ActionArgs.requiredInt(args, "y", -10000, 10000);
            return "Scroll " + delta(args) + " at (" + x + "," + y + ")";
        } catch (RuntimeException e) { return "Invalid input.scroll arguments: " + e.getMessage(); }
    }
    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }
    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            int x = ActionArgs.requiredInt(args, "x", -10000, 10000);
            int y = ActionArgs.requiredInt(args, "y", -10000, 10000);
            double delta = delta(args);
            if (ctx != null && ctx.cancelled()) { actions.releaseAll(); return ToolResult.error("Cancelled"); }
            return ToolResult.ok(actions.scroll(x, y, delta));
        } catch (Exception e) { actions.releaseAll(); return ToolResult.error(ToolSupport.errorMessage(e)); }
    }
}
