package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ReachCheckTest {
    @Test
    void distanceBoundaryIsInclusiveAndBeyondFails() {
        assertTrue(ReachCheck.withinDistance(0, 0, 0, 3, 4, 0, 5.0));
        assertTrue(ReachCheck.withinDistance(0, 0, 0, 0, 0, 0, 0.1));
        assertFalse(ReachCheck.withinDistance(0, 0, 0, 3, 4, 0, 5.0 - 0.001));
        assertFalse(ReachCheck.withinDistance(0, 0, 0, 3, 4, 0, 4.999));
    }

    @Test
    void reachMustBePositiveAndFinite() {
        assertTrue(ReachCheck.validReach(4.5));
        assertFalse(ReachCheck.validReach(0));
        assertFalse(ReachCheck.validReach(-1));
        assertFalse(ReachCheck.validReach(Double.NaN));
        assertFalse(ReachCheck.validReach(Double.POSITIVE_INFINITY));
        assertFalse(ReachCheck.withinDistance(Double.NaN, 0, 0, 1, 0, 0, 5));
    }
}
