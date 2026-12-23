package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ConfirmationOverlayLayoutTest {
    @Test
    void layoutStaysInsideScreenForManySizesAndBothModes() {
        int[][] sizes = {
                {60, 40}, {80, 60}, {120, 80}, {320, 240},
                {427, 240}, {640, 360}, {945, 983}, {1920, 1080}
        };
        for (int[] size : sizes) {
            for (boolean allowSession : new boolean[]{true, false}) {
                ConfirmationOverlayLayout.Layout layout =
                        ConfirmationOverlayLayout.compute(size[0], size[1], allowSession);
                ConfirmationOverlayLayout.Rect panel = layout.panel();
                assertTrue(panel.x() >= 0 && panel.y() >= 0, "panel origin " + size[0] + "x" + size[1]);
                assertTrue(panel.x() + panel.w() <= size[0] && panel.y() + panel.h() <= size[1]);
                assertTrue(panel.w() >= 1 && panel.h() >= 1);
                ConfirmationOverlayLayout.Rect[] buttons = allowSession
                        ? new ConfirmationOverlayLayout.Rect[]{layout.allowOnce(), layout.allowSession(),
                        layout.allowAll(), layout.deny()}
                        : new ConfirmationOverlayLayout.Rect[]{layout.allowOnce(), layout.allowAll(), layout.deny()};
                for (ConfirmationOverlayLayout.Rect button : buttons) {
                    assertTrue(button.w() >= 1 && button.h() >= 1);
                    assertTrue(button.x() >= panel.x() && button.y() >= panel.y());
                    assertTrue(button.x() + button.w() <= panel.x() + panel.w(), "button inside panel width");
                    assertTrue(button.y() + button.h() <= panel.y() + panel.h(), "button inside panel height");
                    assertTrue(button.x() >= 0 && button.y() >= 0 && button.x() + button.w() <= size[0]
                            && button.y() + button.h() <= size[1]);
                }
                for (int i = 0; i < buttons.length; i++) {
                    for (int j = i + 1; j < buttons.length; j++) {
                        assertFalse(overlaps(buttons[i], buttons[j]), "buttons overlap " + size[0] + "x" + size[1]);
                    }
                }
                assertEquals(allowSession, layout.showAllowSession());
                assertTrue(layout.textWidth() >= 1);
            }
        }
    }

    private static boolean overlaps(ConfirmationOverlayLayout.Rect a, ConfirmationOverlayLayout.Rect b) {
        return a.x() < b.x() + b.w() && b.x() < a.x() + a.w()
                && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
    }

    @Test
    void rectContainsUsesInclusiveBounds() {
        ConfirmationOverlayLayout.Rect rect = new ConfirmationOverlayLayout.Rect(10, 20, 30, 40);
        assertTrue(rect.contains(10, 20));
        assertTrue(rect.contains(39, 59));
        assertTrue(rect.contains(40, 60));
        assertFalse(rect.contains(9, 20));
        assertFalse(rect.contains(10, 61));
    }

    @Test
    void overlayIsEligibleForNonKeiOsScreensIncludingSettings() {
        assertFalse(KeiConfirmationOverlay.isOverlayEligible(null));
        assertTrue(KeiConfirmationOverlay.isOverlayEligible(new Object()));
    }
}
