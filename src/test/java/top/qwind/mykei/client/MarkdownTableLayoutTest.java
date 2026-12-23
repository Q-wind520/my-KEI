package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class MarkdownTableLayoutTest {
    @Test
    void allocatesColumnWidthsProportionallyAndFillsAvailableSpace() {
        int[] widths = MarkdownTableLayout.columnContentWidths(new int[]{10, 100}, 125);
        int inner = 125 - MarkdownTableLayout.BORDER * 2
                - 2 * MarkdownTableLayout.CELL_PADDING_X * 2;
        assertEquals(2, widths.length);
        assertEquals(inner, widths[0] + widths[1]);
        assertTrue(widths[0] >= 6);
        assertTrue(widths[1] > widths[0]);

        int[] equal = MarkdownTableLayout.columnContentWidths(new int[]{0, 0}, 100);
        assertEquals(100 - MarkdownTableLayout.BORDER * 2
                - 2 * MarkdownTableLayout.CELL_PADDING_X * 2, equal[0] + equal[1]);
        assertTrue(Math.abs(equal[0] - equal[1]) <= 1);

        int[] many = MarkdownTableLayout.columnContentWidths(new int[]{1, 1, 1, 1, 1, 1, 1, 1}, 100);
        assertEquals(100 - MarkdownTableLayout.BORDER * 2
                - 8 * MarkdownTableLayout.CELL_PADDING_X * 2, Arrays.stream(many).sum());
        for (int width : many) {
            assertTrue(width >= 1);
        }
    }

    @Test
    void handlesEmptyAndNarrowInputs() {
        assertEquals(0, MarkdownTableLayout.columnContentWidths(new int[0], 100).length);
        int[] narrow = MarkdownTableLayout.columnContentWidths(new int[]{100, 1}, 60);
        assertTrue(narrow[0] >= 1 && narrow[1] >= 1);
        assertEquals(60 - 2 - 2 * MarkdownTableLayout.CELL_PADDING_X * 2, narrow[0] + narrow[1]);
    }
}
