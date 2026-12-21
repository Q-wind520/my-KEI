package top.qwind.mykei.config;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class KeiColorsTest {
    @Test
    void normalizesAndParsesHexColors() {
        assertEquals("#FDA1A0", KeiColors.normalizeHex(" #fda1a0 "));
        assertEquals("#00FF10", KeiColors.normalizeHex("00ff10"));
        assertNull(KeiColors.normalizeHex("#12345"));
        assertNull(KeiColors.normalizeHex("red"));
        assertNull(KeiColors.normalizeHex(null));
        assertEquals(0xFFFDA1A0, KeiColors.parseHex("#FDA1A0", 0));
        assertEquals(0xFF00FF10, KeiColors.parseHex("00ff10", 0));
        assertEquals(0xFF123456, KeiColors.parseHex("bad", 0xFF123456));
    }

    @Test
    void mixesColorsAndAppliesAlpha() {
        assertEquals(0xFF808080, KeiColors.mix(0xFF000000, 0xFFFFFFFF, 0.5));
        assertTrue(Math.abs(((KeiColors.mix(0xFF000000, 0xFFFFFFFF, 0.25) >>> 16) & 0xFF) - 64) <= 1);
        assertEquals(0x80AABBCC, KeiColors.withAlpha(0xFFAABBCC, 0x80));
        assertEquals(0xFFAABBCC, KeiColors.withAlpha(0x00AABBCC, 0x1FF));
    }
}
