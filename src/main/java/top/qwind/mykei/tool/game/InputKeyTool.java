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

public final class InputKeyTool implements KeiTool {
    private final InputActions actions;
    public InputKeyTool(InputActions actions) { this.actions = actions; }
    @Override public String name() { return "input.key"; }
    @Override public String description() {
        return "Fallback GUI input: send a keyboard key (e.g. escape, e, tab, space, f5, or key.keyboard.<name>) to the "
                + "currently open non-KEI screen. action is tap (default), press or release; optional modifiers bitmask.";
    }
    @Override public JsonObject inputSchema() { return InputToolSchema.keySchema(); }
    @Override public PermissionLevel permission() { return PermissionLevel.PLAY; }
    @Override public boolean requiresConfirmation() { return true; }
    private static String action(JsonObject args) {
        if (args == null || !args.has("action") || args.get("action").isJsonNull()) return "tap";
        if (!args.get("action").isJsonPrimitive() || !args.get("action").getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("action must be tap, press or release");
        String value = args.get("action").getAsString().trim().toLowerCase(Locale.ROOT);
        if (!value.equals("tap") && !value.equals("press") && !value.equals("release"))
            throw new IllegalArgumentException("action must be tap, press or release");
        return value;
    }
    @Override public String preview(JsonObject args) {
        try {
            String key = ActionArgs.requiredString(args, "key", 64);
            String text = "Press key " + key + " (" + action(args) + ")";
            return text.length() > 80 ? text.substring(0, 80) : text;
        } catch (RuntimeException e) { return "Invalid input.key arguments: " + e.getMessage(); }
    }
    @Override public ToolResult execute(JsonObject args) { return execute(args, ToolContext.none()); }
    @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            String key = ActionArgs.requiredString(args, "key", 64);
            String action = action(args);
            int modifiers = ActionArgs.intInRange(args, "modifiers", 0, 32, 0);
            if (ctx != null && ctx.cancelled()) { actions.releaseAll(); return ToolResult.error("Cancelled"); }
            return ToolResult.ok(actions.key(key, action, modifiers));
        } catch (Exception e) { actions.releaseAll(); return ToolResult.error(ToolSupport.errorMessage(e)); }
    }
}
