package top.qwind.mykei.client;

public final class ConfirmationOverlayLayout {
    public record Rect(int x, int y, int w, int h) {
        public boolean contains(int px, int py) {
            return px >= x && px <= x + w && py >= y && py <= y + h;
        }
    }

    public record Layout(Rect panel, Rect allowOnce, Rect allowSession, Rect allowAll, Rect deny,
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

        int padding = panelW >= 32 ? 8 : 0;
        int gap = panelW >= 48 ? 4 : 1;
        int innerW = Math.max(1, panelW - padding * 2);
        int buttonH = Math.max(1, Math.min(18, (panelH - padding * 2 - gap) / 2));
        int halfW = Math.max(1, (innerW - gap) / 2);
        int row2Y = panelY + panelH - padding - buttonH;
        if (row2Y < panelY) {
            row2Y = panelY;
        }
        int row1Y = row2Y - gap - buttonH;
        if (row1Y < panelY) {
            row1Y = panelY;
        }
        int startX = panelX + padding;

        Rect allowOnce = new Rect(startX, row1Y, halfW, buttonH);
        Rect allowSessionRect;
        Rect allowAll;
        Rect deny;
        if (allowSession) {
            allowSessionRect = new Rect(startX + halfW + gap, row1Y, halfW, buttonH);
            allowAll = new Rect(startX, row2Y, halfW, buttonH);
            deny = new Rect(startX + halfW + gap, row2Y, halfW, buttonH);
        } else {
            allowSessionRect = new Rect(0, 0, 0, 0);
            allowAll = new Rect(startX + halfW + gap, row1Y, halfW, buttonH);
            deny = new Rect(startX, row2Y, innerW, buttonH);
        }
        int textW = innerW;
        int textTop = panelY + (panelH >= 32 ? 6 : 1);
        return new Layout(panel, allowOnce, allowSessionRect, allowAll, deny, textW, textTop, allowSession);
    }
}
