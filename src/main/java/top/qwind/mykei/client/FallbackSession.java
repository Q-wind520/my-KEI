package top.qwind.mykei.client;

public final class FallbackSession {
    public enum TickAction {
        NONE, REOPEN_KEI
    }

    private boolean active;
    private boolean keiWasOpen;
    private Object expectedScreen;

    public synchronized void begin(boolean keiWasOpen) {
        begin(keiWasOpen, null);
    }

    public synchronized void begin(boolean keiWasOpen, Object expectedScreen) {
        if (active) {
            return;
        }
        active = true;
        this.keiWasOpen = keiWasOpen;
        this.expectedScreen = expectedScreen;
    }

    public synchronized boolean isActive() {
        return active;
    }

    public synchronized boolean keiWasOpen() {
        return keiWasOpen;
    }

    public synchronized boolean canReopenKei() {
        return active && keiWasOpen;
    }

    public synchronized void expectScreen(Object screen) {
        if (active) {
            expectedScreen = screen;
        }
    }

    public synchronized boolean isUnexpectedScreen(Object screen) {
        return active && screen != null && expectedScreen != null && screen != expectedScreen;
    }

    /**
     * Advances the fallback state machine for one client tick. KeiClientEvents only
     * performs the returned UI action and updates its last-screen tracking.
     */
    public synchronized TickAction onTick(boolean previousKei, Object current, boolean currentKei,
                                          boolean controllerRunning, boolean recentToolActivity,
                                          boolean actionActive) {
        if (!active) {
            if (previousKei && current != null && !currentKei && recentToolActivity) {
                begin(true, current);
            }
            return TickAction.NONE;
        }
        if (currentKei) {
            close();
            return TickAction.NONE;
        }
        if (current == null) {
            if (controllerRunning) {
                return TickAction.NONE;
            }
            if (canReopenKei()) {
                close();
                return TickAction.REOPEN_KEI;
            }
            close();
            return TickAction.NONE;
        }
        if (isUnexpectedScreen(current)) {
            if (controllerRunning && (actionActive || recentToolActivity)) {
                expectScreen(current);
                return TickAction.NONE;
            }
            reset();
            return TickAction.NONE;
        }
        return TickAction.NONE;
    }

    public synchronized void close() {
        active = false;
        keiWasOpen = false;
        expectedScreen = null;
    }

    public synchronized void reset() {
        close();
    }
}
