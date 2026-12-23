package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConfirmationCardLayoutTest {
    @Test
    void summaryWarningAndButtonsDoNotOverlapAtRealSizes() {
        int[][] sizes = {{427, 240}, {475, 254}, {640, 360}};
        int chatTop = 36;
        for (int[] size : sizes) {
            int height = size[1];
            for (int lineHeight : new int[]{11, 14}) {
                for (boolean operator : new boolean[]{true, false}) {
                    int maxLines = ConfirmationCardLayout.maxSummaryLines(height, chatTop, lineHeight, operator);
                    assertTrue(maxLines >= 1, "max lines at " + size[0] + "x" + height + " lh=" + lineHeight);
                    int cardH = ConfirmationCardLayout.cardHeight(maxLines, lineHeight, operator);
                    int cardY = ConfirmationCardLayout.cardY(height, maxLines, lineHeight, operator);
                    int summaryTop = ConfirmationCardLayout.summaryTop(cardY, lineHeight);
                    int summaryEnd = summaryTop + maxLines * lineHeight;
                    int row1 = ConfirmationCardLayout.buttonRow1Y(height);
                    int row2 = ConfirmationCardLayout.buttonRow2Y(height);
                    int limit = operator ? ConfirmationCardLayout.warningY(height, lineHeight) - 2 : row1 - 4;
                    assertTrue(summaryEnd <= limit,
                            "summary overlaps warning/buttons at " + size[0] + "x" + height + " lh=" + lineHeight);
                    if (operator) {
                        assertTrue(ConfirmationCardLayout.warningY(height, lineHeight) + lineHeight <= row1 - 2,
                                "warning overlaps button row at " + size[0] + "x" + height);
                    }
                    assertTrue(cardY >= chatTop, "card leaves chat area at " + size[0] + "x" + height);
                    assertEquals(height - 38, cardY + cardH);
                    assertTrue(cardY <= row1 && row2 + ConfirmationCardLayout.BUTTON_H <= height);
                    assertTrue(row1 + ConfirmationCardLayout.BUTTON_H <= row2);
                }
            }
        }
    }
}
