package top.qwind.mykei.client;

final class KeiSettingsLayout {
    static final int CONTENT_TOP = 58;
    static final int BOTTOM_RESERVE = 48;
    static final int BACK_W = 120;
    static final int BACK_H = 20;
    static final int BACK_BOTTOM_MARGIN = 6;
    static final int STATUS_OFFSET = 42;
    static final int SWATCH_Y = 74;
    static final int SWATCH_SIZE = 22;
    static final int APPEARANCE_ROW_LABEL_Y = 100;
    static final int APPEARANCE_ROW_Y = 114;
    static final int CONTROL_H = 20;
    static final int FONT_LABEL_Y = 144;
    static final int FONT_OPTION_Y = 158;
    static final int PREVIEW_Y = 184;
    static final int SIZE_LABEL_Y = 214;
    static final int SIZE_OPTION_Y = 228;
    static final int NOTE_Y = 254;
    static final int PERMISSIONS_LEVEL_Y = 72;
    static final int PERMISSIONS_LEVEL_GAP = 26;
    static final int PERMISSIONS_WARN_Y = 156;
    static final int PERMISSIONS_CONFIRM_Y = 196;
    static final int CONFIRM_H = 16;

    record Rect(int x, int y, int w, int h) {
    }

    private KeiSettingsLayout() {
    }

    static int contentBottom(int screenHeight) {
        return Math.max(CONTENT_TOP + 1, screenHeight - BOTTOM_RESERVE);
    }

    static int contentHeight(int screenHeight) {
        return Math.max(1, contentBottom(screenHeight) - CONTENT_TOP);
    }

    static Rect backRect(int screenWidth, int screenHeight) {
        return new Rect(screenWidth / 2 - BACK_W / 2, screenHeight - BACK_H - BACK_BOTTOM_MARGIN, BACK_W, BACK_H);
    }

    static Rect statusRect(int screenWidth, int screenHeight, int lineHeight) {
        return new Rect(16, screenHeight - STATUS_OFFSET, Math.max(0, screenWidth - 32), Math.max(1, lineHeight));
    }

    static int contentExtent(int tab, int lineHeight) {
        int lh = Math.max(8, lineHeight);
        return switch (tab) {
            case 0 -> Math.max(216, 246 + 2 * lh + 4);
            case 1 -> NOTE_Y + 3 * lh + 4;
            case 2 -> PERMISSIONS_CONFIRM_Y + CONFIRM_H + 6;
            case 3 -> 284;
            default -> 220;
        };
    }

    static int maxScroll(int screenHeight, int tab, int lineHeight) {
        return Math.max(0, contentExtent(tab, lineHeight) - contentBottom(screenHeight));
    }

    static int clampScroll(int scroll, int screenHeight, int tab, int lineHeight) {
        return Math.max(0, Math.min(maxScroll(screenHeight, tab, lineHeight), scroll));
    }
}
