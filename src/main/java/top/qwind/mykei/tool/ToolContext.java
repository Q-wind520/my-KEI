package top.qwind.mykei.tool;

import java.util.function.BooleanSupplier;
import top.qwind.mykei.action.ActionController;

public final class ToolContext {
    private final BooleanSupplier cancelled;
    private final ActionController actions;

    public ToolContext(BooleanSupplier cancelled, ActionController actions) {
        this.cancelled = cancelled;
        this.actions = actions;
    }

    public boolean cancelled() {
        return cancelled != null && cancelled.getAsBoolean();
    }

    public ActionController actions() {
        return actions;
    }

    public static ToolContext none() {
        return new ToolContext(() -> false, new ActionController());
    }
}
