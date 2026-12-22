package top.qwind.mykei.client;

public final class ConfirmationOverlayLayout {
    public record Rect(int x, int y, int w, int h) {
        public boolean contains(int px, int py) {
            return px >= x && px <= x + w && py >= y && py <= y + h;
        }
    }

    public record Layout(Rect panel, Rect allowOnce, Rect allowSession, Rect deny,
                         int textWidth, int textTop, boolean showAllowSession) {
    }

    private ConfirmationOverlayLayout() {
    }

    public static Layout compute(int screenWidth, int screenHeight, boolean allowSession) {
        int width = Math.max(1, screenWidth);
        int height = Math.max(1, screenHeight);
        int margin = width >= 40 ? 8 : 0;
        int panelW = Math.max(1, Math.min(260, width - margin * 2));
        int panelH = Math.max(1, Math.min(132, height - Math.max(0, margin)));
        int panelX = Math.max(0, (width - panelW) / 2);
        int panelY = Math.max(0, (height - panelH) / 2);
        Rect panel = new Rect(panelX, panelY, panelW, panelH);

        int count = allowSession ? 3 : 2;
        int padding = panelW >= 32 ? 8 : 0;
        int gap = panelW >= 48 ? 6 : 1;
        int buttonH = Math.max(1, Math.min(18, panelH - padding * 2 - (panelH >= 48 ? 16 : 0)));
        int available = Math.max(count, panelW - padding * 2 - gap * (count - 1));
        int buttonW = Math.max(1, available / count);
        int buttonY = panelY + panelH - padding - buttonH;
        if (buttonY < panelY) {
            buttonY = panelY;
        }
        int startX = panelX + padding;
        Rect allowOnce = new Rect(startX, buttonY, buttonW, buttonH);
        Rect allowSessionRect;
        Rect deny;
        if (allowSession) {
            allowSessionRect = new Rect(startX + (buttonW + gap), buttonY, buttonW, buttonH);
            deny = new Rect(startX + (buttonW + gap) * 2, buttonY, buttonW, buttonH);
        } else {
            allowSessionRect = new Rect(0, 0, 0, 0);
            deny = new Rect(startX + (buttonW + gap), buttonY, buttonW, buttonH);
        }
        int textW = Math.max(1, panelW - padding * 2);
        int textTop = panelY + (panelH >= 32 ? 6 : 1);
        return new Layout(panel, allowOnce, allowSessionRect, deny, textW, textTop, allowSession);
    }
}
