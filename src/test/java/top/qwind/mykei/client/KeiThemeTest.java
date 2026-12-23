package top.qwind.mykei.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeiThemeTest {
    @Test
    void scalesOnlyAlphaAndClampsOpacity() {
        assertEquals(0xFF140E13, KeiTheme.applyOpacity(0xFF140E13, 100));
        assertEquals(0xB3140E13, KeiTheme.applyOpacity(0xFF140E13, 70));
        assertEquals(0x79100D12, KeiTheme.applyOpacity(0xF2100D12, 50));
        assertEquals(0x66140E13, KeiTheme.applyOpacity(0xFF140E13, 10));
        assertEquals(0xFF140E13, KeiTheme.applyOpacity(0xFF140E13, 200));
        assertEquals(40, KeiTheme.clampOpacity(0));
        assertEquals(100, KeiTheme.clampOpacity(255));
    }

    @Test
    void picksReadableOnAccentText() {
        assertEquals(0xFF1B1318, KeiTheme.onAccentFor(0xFFFDA1A0));
        assertEquals(0xFF1B1318, KeiTheme.onAccentFor(0xFF8FB8FF));
        assertEquals(0xFF1B1318, KeiTheme.onAccentFor(0xFF909090));
        assertEquals(0xFF1B1318, KeiTheme.onAccentFor(0xFFFF00FF));
        assertEquals(0xFFF8ECEE, KeiTheme.onAccentFor(0xFF1B2A5E));
        assertEquals(0xFFF8ECEE, KeiTheme.onAccentFor(0xFF000000));
    }
}
