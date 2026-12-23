package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class KeiLabelFitTest {
    @Test
    void usesShortLabelOnlyWhenFullLabelDoesNotFitAndShortDoes() {
        assertEquals("Allow once", KeiLabelFit.choose("Allow once", "Once", 52, 20, 52));
        assertEquals("Session", KeiLabelFit.choose("Allow session", "Session", 66, 42, 52));
        assertEquals("Session", KeiLabelFit.choose("Allow session", "Session", 66, 42, 50));
        assertEquals("Allow session", KeiLabelFit.choose("Allow session", "Session", 66, 42, 115));
        assertEquals("Allow session", KeiLabelFit.choose("Allow session", "Session", 66, 54, 52));
    }
}
