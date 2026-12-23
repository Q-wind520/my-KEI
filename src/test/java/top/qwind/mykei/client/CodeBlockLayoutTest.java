package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CodeBlockLayoutTest {
    @Test
    void placesCopyButtonInsideRightEdgeOfHeader() {
        CodeBlockLayout.Rect rect = CodeBlockLayout.copyButton(100, 40, 200, 14, 44);
        assertEquals(new CodeBlockLayout.Rect(252, 41, 44, 12), rect);
        assertTrue(CodeBlockLayout.hit(rect, 252, 41));
        assertTrue(CodeBlockLayout.hit(rect, 295, 52));
        assertFalse(CodeBlockLayout.hit(rect, 251, 41));
        assertFalse(CodeBlockLayout.hit(rect, 296, 53));
    }

    @Test
    void enforcesMinimumButtonSizeAndHandlesSmallRows() {
        CodeBlockLayout.Rect rect = CodeBlockLayout.copyButton(10, 20, 50, 6, 4);
        assertEquals(24, rect.w());
        assertEquals(10, rect.h());
        assertEquals(32, rect.x());
        assertEquals(21, rect.y());
        assertFalse(CodeBlockLayout.hit(null, 0, 0));
    }
}
