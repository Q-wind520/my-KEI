package top.qwind.mykei.tool;

import java.util.function.BooleanSupplier;
import top.qwind.mykei.action.ActionController;

public final class ToolContext {
    public static final int DEFAULT_MAX_RESULT_CHARS = 8000;

    private final BooleanSupplier cancelled;
    private final ActionController actions;
    private final int maxResultChars;

    public ToolContext(BooleanSupplier cancelled, ActionController actions) {
        this(cancelled, actions, DEFAULT_MAX_RESULT_CHARS);
    }

    public ToolContext(BooleanSupplier cancelled, ActionController actions, int maxResultChars) {
        this.cancelled = cancelled;
        this.actions = actions;
        this.maxResultChars = maxResultChars > 0 ? maxResultChars : DEFAULT_MAX_RESULT_CHARS;
    }

    public boolean cancelled() {
        return cancelled != null && cancelled.getAsBoolean();
    }

    public ActionController actions() {
        return actions;
    }

    public int maxResultChars() {
        return maxResultChars;
    }

    public static ToolContext none() {
        return new ToolContext(() -> false, new ActionController());
    }
}
