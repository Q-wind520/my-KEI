package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KeiHeaderLayoutTest {
    @Test
    void alwaysKeepsChipAwayFromTitleAndStatusAndReservesMetaSpace() {
        int[][] cases = {
                {427, 80, 54, 140, 116},
                {427, 80, 54, 150, 300},
                {475, 90, 60, 160, 116},
                {427, 104, 70, 190, 150}
        };
        for (int[] c : cases) {
            int width = c[0];
            int titleEnd = c[1];
            int chipW = c[2];
            int statusW = c[3];
            KeiHeaderLayout.Layout layout = KeiHeaderLayout.compute(width, titleEnd, chipW, statusW, c[4]);
            assertTrue(layout.chipX() >= titleEnd + 6);
            assertTrue(layout.chipX() + layout.chipW() <= layout.statusX() - 6,
                    "chip overlaps status at " + width + " statusW=" + statusW);
            assertTrue(layout.statusX() + statusW <= width - 10);
            assertTrue(layout.metaRight() <= layout.statusX() - 10);
            assertTrue(layout.metaBudget() >= 0);
            assertTrue(layout.metaLeft() + layout.metaBudget() <= layout.metaRight());
        }
    }

    @Test
    void hidesMetaWhenNoSpaceButStillPlacesChip() {
        KeiHeaderLayout.Layout layout = KeiHeaderLayout.compute(427, 80, 60, 220, 300);
        assertTrue(layout.metaBudget() >= 0);
        assertTrue(layout.chipX() >= 0);
        assertTrue(layout.chipX() + layout.chipW() <= layout.statusX() - 6);
    }
}
