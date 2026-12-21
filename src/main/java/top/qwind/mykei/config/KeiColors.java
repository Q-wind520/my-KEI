package top.qwind.mykei.config;

import java.util.Locale;

public final class KeiColors {
    private KeiColors() {
    }

    public static String normalizeHex(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.startsWith("#")) {
            text = text.substring(1);
        }
        if (!text.matches("[0-9a-fA-F]{6}")) {
            return null;
        }
        return "#" + text.toUpperCase(Locale.ROOT);
    }

    public static int parseHex(String value, int fallback) {
        String normalized = normalizeHex(value);
        if (normalized == null) {
            return fallback;
        }
        try {
            return 0xFF000000 | Integer.parseInt(normalized.substring(1), 16);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static int mix(int from, int to, double amount) {
        double t = Math.max(0.0, Math.min(1.0, amount));
        int a = (int) Math.round(alpha(from) + (alpha(to) - alpha(from)) * t);
        int r = (int) Math.round(red(from) + (red(to) - red(from)) * t);
        int g = (int) Math.round(green(from) + (green(to) - green(from)) * t);
        int b = (int) Math.round(blue(from) + (blue(to) - blue(from)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static int alpha(int color) {
        return (color >>> 24) & 0xFF;
    }

    private static int red(int color) {
        return (color >>> 16) & 0xFF;
    }

    private static int green(int color) {
        return (color >>> 8) & 0xFF;
    }

    private static int blue(int color) {
        return color & 0xFF;
    }
}
