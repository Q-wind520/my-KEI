package top.qwind.mykei.client;

final class ConfirmationCardLayout {
    static final int BUTTON_H = 20;
    static final int ROW_GAP = 4;
    static final int BOTTOM_MARGIN = 6;
    static final int TOP_PAD = 8;
    static final int TITLE_GAP = 4;
    static final int SUMMARY_GAP = 4;
    static final int WARN_GAP = 4;
    static final int BUTTON_BOTTOM_OFFSET = 44;
    static final int BUTTON_ROWS = 2;

    private ConfirmationCardLayout() {
    }

    static int buttonRow2Y(int screenHeight) {
        return screenHeight - BUTTON_BOTTOM_OFFSET - BUTTON_H;
    }

    static int buttonRow1Y(int screenHeight) {
        return buttonRow2Y(screenHeight) - BUTTON_H - ROW_GAP;
    }

    static int cardBottom(int screenHeight) {
        return buttonRow2Y(screenHeight) + BUTTON_H + BOTTOM_MARGIN;
    }

    static int warningY(int screenHeight, int lineHeight) {
        int lh = Math.max(8, lineHeight);
        return buttonRow1Y(screenHeight) - lh - WARN_GAP;
    }

    static int fixedHeight(int lineHeight, boolean operatorAction) {
        int lh = Math.max(8, lineHeight);
        int buttonsHeight = BUTTON_ROWS * BUTTON_H + (BUTTON_ROWS - 1) * ROW_GAP;
        return TOP_PAD + lh + TITLE_GAP + SUMMARY_GAP + buttonsHeight + BOTTOM_MARGIN
                + (operatorAction ? lh + WARN_GAP : 0);
    }

    static int maxSummaryLines(int screenHeight, int chatTop, int lineHeight, boolean operatorAction) {
        int lh = Math.max(8, lineHeight);
        int available = cardBottom(screenHeight) - (chatTop + lh) - fixedHeight(lh, operatorAction);
        return Math.max(1, available / lh);
    }

    static int cardHeight(int lineCount, int lineHeight, boolean operatorAction) {
        int lh = Math.max(8, lineHeight);
        return fixedHeight(lh, operatorAction) + Math.max(1, lineCount) * lh;
    }

    static int cardY(int screenHeight, int lineCount, int lineHeight, boolean operatorAction) {
        return cardBottom(screenHeight) - cardHeight(lineCount, lineHeight, operatorAction);
    }

    static int summaryTop(int cardY, int lineHeight) {
        int lh = Math.max(8, lineHeight);
        return cardY + TOP_PAD + lh + TITLE_GAP;
    }

    static int titleY(int cardY) {
        return cardY + TOP_PAD;
    }
}
