package top.qwind.mykei.client;

final class KeiHeaderLayout {
    record Layout(int statusX, int chipX, int chipY, int chipW, int chipH,
                  int metaLeft, int metaRight, int metaBudget) {
    }

    private KeiHeaderLayout() {
    }

    static Layout compute(int screenWidth, int titleEnd, int chipWidth, int statusWidth, int metaWidth) {
        int statusX = Math.max(titleEnd + 8, screenWidth - statusWidth - 10);
        int chipX = chipWidth > 0 ? titleEnd + 12 : -1;
        int chipY = 7;
        int chipH = 16;
        int metaRight = statusX - 14;
        int metaLeft = chipWidth > 0 ? chipX + chipWidth + 8 : titleEnd + 10;
        int budget = Math.max(0, metaRight - metaLeft);
        if (budget == 0) {
            metaLeft = metaRight;
        }
        return new Layout(statusX, chipX, chipY, chipWidth, chipH, metaLeft, metaRight, budget);
    }
}
