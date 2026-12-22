package top.qwind.mykei.client;

public final class FallbackSession {
    private boolean active;
    private boolean keiWasOpen;
    private boolean reopenRequested;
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
        reopenRequested = false;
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

    public synchronized void requestReopen() {
        if (canReopenKei()) {
            reopenRequested = true;
        }
    }

    public synchronized boolean wantsReopen() {
        return active && reopenRequested;
    }

    public synchronized void clearReopen() {
        reopenRequested = false;
    }

    public synchronized void expectScreen(Object screen) {
        if (active) {
            expectedScreen = screen;
        }
    }

    public synchronized boolean isUnexpectedScreen(Object screen) {
        return active && screen != null && expectedScreen != null && screen != expectedScreen;
    }

    public synchronized void close() {
        active = false;
        keiWasOpen = false;
        reopenRequested = false;
        expectedScreen = null;
    }

    public synchronized void reset() {
        close();
    }
}
