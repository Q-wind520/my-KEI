package top.qwind.mykei.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeiSliderMathTest {
    @Test
    void snapsDragPositionToSteppedValue() {
        assertEquals(40, KeiSliderMath.snap(-100, 10, 80, 40, 100, 5));
        assertEquals(100, KeiSliderMath.snap(1000, 10, 80, 40, 100, 5));
        assertEquals(70, KeiSliderMath.snap(50, 10, 80, 40, 100, 5));
        assertEquals(85, KeiSliderMath.snap(71.6, 10, 80, 40, 100, 5));
        assertEquals(40, KeiSliderMath.snap(50, 10, 0, 40, 100, 5));
        assertEquals(70, KeiSliderMath.snap(50, 10, 80, 40, 100, 0));
        assertEquals(60, KeiSliderMath.snap(50, 10, 80, 60, 60, 5));
    }
}
