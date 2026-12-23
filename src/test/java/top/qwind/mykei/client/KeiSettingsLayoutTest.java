package top.qwind.mykei.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeiSettingsLayoutTest {
    @Test
    void fixedChromeNeverOverlapsContentOrItselfAtRealSizes() {
        int[][] sizes = {{427, 240}, {475, 254}, {480, 270}, {640, 360}};
        for (int[] size : sizes) {
            int w = size[0];
            int h = size[1];
            int viewportTop = KeiSettingsLayout.CONTENT_TOP;
            int viewportBottom = KeiSettingsLayout.contentBottom(h);
            assertTrue(viewportBottom > viewportTop, "viewport must be positive at " + w + "x" + h);
            KeiSettingsLayout.Rect status = KeiSettingsLayout.statusRect(w, h, 11);
            KeiSettingsLayout.Rect back = KeiSettingsLayout.backRect(w, h);
            assertTrue(viewportBottom <= status.y(), "content viewport overlaps status at " + w + "x" + h);
            assertTrue(status.y() + status.h() <= back.y(), "status overlaps back at " + w + "x" + h);
            assertTrue(back.y() + back.h() <= h, "back offscreen at " + w + "x" + h);
            assertTrue(back.x() >= 0 && back.x() + back.w() <= w, "back offscreen horizontally at " + w + "x" + h);
            assertTrue(status.x() >= 0 && status.x() + status.w() <= w, "status offscreen at " + w + "x" + h);
        }
    }

    @Test
    void contentScrollsWhenViewportIsShortAndFitsWhenTall() {
        for (int tab = 0; tab <= 3; tab++) {
            int maxSmall = KeiSettingsLayout.maxScroll(240, tab, 11);
            assertTrue(maxSmall > 0, "tab " + tab + " should scroll at 240 height");
            int maxTall = KeiSettingsLayout.maxScroll(360, tab, 11);
            assertEquals(0, maxTall, "tab " + tab + " should fit at 360 height");
            assertEquals(0, KeiSettingsLayout.clampScroll(-10, 240, tab, 11));
            assertEquals(maxSmall, KeiSettingsLayout.clampScroll(maxSmall + 50, 240, tab, 11));
        }
    }

    @Test
    void appearanceRowsDoNotOverlap() {
        assertTrue(KeiSettingsLayout.SWATCH_Y + KeiSettingsLayout.SWATCH_SIZE
                <= KeiSettingsLayout.APPEARANCE_ROW_LABEL_Y);
        assertTrue(KeiSettingsLayout.APPEARANCE_ROW_Y + KeiSettingsLayout.CONTROL_H
                <= KeiSettingsLayout.FONT_LABEL_Y);
        assertTrue(KeiSettingsLayout.FONT_OPTION_Y + KeiSettingsLayout.CONTROL_H
                <= KeiSettingsLayout.PREVIEW_Y);
        assertTrue(KeiSettingsLayout.PREVIEW_Y + 2 * 14 <= KeiSettingsLayout.SIZE_LABEL_Y);
        assertTrue(KeiSettingsLayout.SIZE_OPTION_Y + KeiSettingsLayout.CONTROL_H
                <= KeiSettingsLayout.NOTE_Y);
        assertTrue(KeiSettingsLayout.PERMISSIONS_CONFIRM_Y + KeiSettingsLayout.CONFIRM_H
                <= KeiSettingsLayout.contentExtent(2, 11));
    }
}
