package top.qwind.mykei.client;

public final class FallbackSession {
    private boolean active;
    private boolean keiWasOpen;
    private boolean reopenRequested;

    public synchronized void begin(boolean keiWasOpen) {
        if (active) {
            return;
        }
        active = true;
        this.keiWasOpen = keiWasOpen;
        reopenRequested = false;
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

    public synchronized void close() {
        active = false;
        keiWasOpen = false;
        reopenRequested = false;
    }

    public synchronized void reset() {
        close();
    }
}
