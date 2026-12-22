package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import java.util.Locale;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.InputActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class InputClickTool implements KeiTool {
    private final InputActions actions;
    public InputClickTool(InputActions actions) { this.actions = actions; }
    @Override public String name() { return "input.click"; }
    @Override public String description() {
        return "Fallback GUI input: click at (x,y) on the currently open non-KEI screen with left (default), right or middle button.";
    }
    @Override public JsonObject inputSchema() { return InputToolSchema.clickSchema(); }
    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
    @Override public boolean requiresConfirmation() { return true; }
    private static String button(JsonObject args) {
        if (args == null || !args.has("button") || args.get("button").isJsonNull()) return "left";
        if (!args.get("button").isJsonPrimitive() || !args.get("button").getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("button must be left, right or middle");
        String value = args.get("button").getAsString().trim().toLowerCase(Locale.ROOT);
        if (!value.equals("left") && !value.equals("right") && !value.equals("middle"))
            throw new IllegalArgumentException("button must be left, right or middle");
        return value;
    }
    @Override public String preview(JsonObject args) {
        try {
            int x = ActionArgs.requiredInt(args, "x", -10000, 10000);
            int y = ActionArgs.requiredInt(args, "y", -10000, 10000);
            return "Click " + button(args) + " at (" + x + "," + y + ") on current screen";
        } catch (RuntimeException e) { return "Invalid input.click arguments: " + e.getMessage(); }
    }
    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }
    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            int x = ActionArgs.requiredInt(args, "x", -10000, 10000);
            int y = ActionArgs.requiredInt(args, "y", -10000, 10000);
            String button = button(args);
            if (ctx != null && ctx.cancelled()) { actions.releaseAll(); return ToolResult.error("Cancelled"); }
            return ToolResult.ok(actions.click(x, y, button));
        } catch (Exception e) { actions.releaseAll(); return ToolResult.error(ToolSupport.errorMessage(e)); }
    }
}
