package top.qwind.mykei.client;

import top.qwind.mykei.config.KeiColors;
import top.qwind.mykei.config.KeiConfig;

public final class KeiTheme {
    public static final int DEFAULT_ACCENT = 0xFFFDA1A0;
    public static final int MIN_OPACITY = 40;
    public static final int MAX_OPACITY = 100;
    public static final int DEFAULT_OPACITY = 100;

    private static final int BG = 0xF2100D12;
    private static final int PANEL = 0xFF140E13;
    private static final int CARD = 0xFF1B1318;
    private static final int SURFACE = 0xFF2D1A20;
    private static final int SURFACE_HOVER = 0xFF3E2831;
    private static final int SURFACE_ACTIVE = 0xFF25151B;
    private static final int HEADER_TOP = 0xFF2E1D25;
    private static final int HEADER_BOTTOM = 0xFF1C1318;
    private static final int BORDER = 0xFF4A2E38;
    private static final int TEXT = 0xFFF8ECEE;
    private static final int TEXT_MUTED = 0xFFC9AEAF;
    private static final int TEXT_DIM = 0xFFA58A90;
    private static final int ASSISTANT_TEXT = 0xFFFFE4E2;
    private static final int TOOL_TEXT = 0xFFCCAEAF;
    private static final int SUCCESS = 0xFF9FE3B0;
    private static final int WARNING = 0xFFF5CE86;
    private static final int DANGER = 0xFFFF8C8C;
    private static final int INFO = 0xFF9ADCF0;
    private static final int ON_ACCENT_DARK = 0xFF1B1318;
    private static final int ON_ACCENT_LIGHT = 0xFFF8ECEE;
    private static final int HUD_BG = 0xC0100D12;
    private static final int OVERLAY_SCRIM = 0x99000000;

    private KeiTheme() {
    }

    public static int clampOpacity(int opacity) {
        return Math.max(MIN_OPACITY, Math.min(MAX_OPACITY, opacity));
    }

    public static int applyOpacity(int color, int opacity) {
        int clamped = clampOpacity(opacity);
        int alpha = (color >>> 24) & 0xFF;
        int scaled = (int) Math.round(alpha * clamped / 100.0);
        return (scaled << 24) | (color & 0x00FFFFFF);
    }

    public static int uiOpacity() {
        try {
            return clampOpacity(KeiConfig.uiOpacity());
        } catch (RuntimeException e) {
            return DEFAULT_OPACITY;
        }
    }

    public static int withUiOpacity(int color) {
        return applyOpacity(color, uiOpacity());
    }

    public static int bg() {
        return withUiOpacity(BG);
    }

    public static int panel() {
        return withUiOpacity(PANEL);
    }

    public static int card() {
        return withUiOpacity(CARD);
    }

    public static int surface() {
        return withUiOpacity(SURFACE);
    }

    public static int surfaceHover() {
        return withUiOpacity(SURFACE_HOVER);
    }

    public static int surfaceActive() {
        return withUiOpacity(SURFACE_ACTIVE);
    }

    public static int headerTop() {
        return withUiOpacity(HEADER_TOP);
    }

    public static int headerBottom() {
        return withUiOpacity(HEADER_BOTTOM);
    }

    public static int border() {
        return BORDER;
    }

    public static int text() {
        return TEXT;
    }

    public static int textMuted() {
        return TEXT_MUTED;
    }

    public static int textDim() {
        return TEXT_DIM;
    }

    public static int assistantText() {
        return ASSISTANT_TEXT;
    }

    public static int toolText() {
        return TOOL_TEXT;
    }

    public static int accent() {
        try {
            return KeiColors.parseHex(KeiConfig.themeColor(), DEFAULT_ACCENT);
        } catch (RuntimeException e) {
            return DEFAULT_ACCENT;
        }
    }

    public static int accentBright() {
        return KeiColors.mix(accent(), 0xFFFFFFFF, 0.28);
    }

    public static int accentSoft() {
        return KeiColors.mix(accent(), 0xFFFFFFFF, 0.62);
    }

    public static int selectedBg() {
        return withUiOpacity(KeiColors.mix(accent(), CARD, 0.22));
    }

    public static int onAccent() {
        return onAccentFor(accent());
    }

    public static int onAccentFor(int accentColor) {
        double accentLuminance = relativeLuminance(accentColor);
        double darkContrast = contrastRatio(accentLuminance, relativeLuminance(ON_ACCENT_DARK));
        double lightContrast = contrastRatio(accentLuminance, relativeLuminance(ON_ACCENT_LIGHT));
        return darkContrast >= lightContrast ? ON_ACCENT_DARK : ON_ACCENT_LIGHT;
    }

    private static double relativeLuminance(int color) {
        double r = linearChannel((color >>> 16) & 0xFF);
        double g = linearChannel((color >>> 8) & 0xFF);
        double b = linearChannel(color & 0xFF);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearChannel(int value) {
        double channel = value / 255.0;
        return channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    private static double contrastRatio(double a, double b) {
        double lighter = Math.max(a, b);
        double darker = Math.min(a, b);
        return (lighter + 0.05) / (darker + 0.05);
    }

    public static int success() {
        return SUCCESS;
    }

    public static int warning() {
        return WARNING;
    }

    public static int danger() {
        return DANGER;
    }

    public static int info() {
        return INFO;
    }

    public static int hudBg() {
        return withUiOpacity(HUD_BG);
    }

    public static int overlayScrim() {
        return OVERLAY_SCRIM;
    }
}
