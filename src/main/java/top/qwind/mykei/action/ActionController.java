package top.qwind.mykei.action;

public final class ActionController {
    public record ActionToken(String toolName, String preview, long startedAt) {
    }

    private ActionToken active;
    private boolean cancelled;

    public synchronized ActionToken begin(String toolName, String preview) {
        if (active != null) {
            throw new IllegalStateException("Another action is active");
        }
        cancelled = false;
        active = new ActionToken(toolName == null ? "" : toolName, preview == null ? "" : preview,
                System.currentTimeMillis());
        return active;
    }

    public synchronized void end(ActionToken token) {
        if (active != null && active.equals(token)) {
            active = null;
        }
    }

    public synchronized void cancel() {
        cancelled = true;
    }

    public synchronized boolean isCancelled() {
        return cancelled;
    }

    public synchronized ActionToken active() {
        return active;
    }

    public synchronized boolean isActive() {
        return active != null;
    }
}
