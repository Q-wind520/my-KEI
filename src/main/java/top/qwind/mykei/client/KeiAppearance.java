package top.qwind.mykei.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import top.qwind.mykei.config.KeiColors;
import top.qwind.mykei.config.KeiConfig;

public final class KeiAppearance {
    public static final int DEFAULT_ACCENT = 0xFFFDA1A0;
    private static final ResourceLocation FONT_DEFAULT = new ResourceLocation("minecraft", "default");
    private static final ResourceLocation FONT_SANS = new ResourceLocation("mykei", "ui_sans");

    private KeiAppearance() {
    }

    public static int accent() {
        try {
            return KeiColors.parseHex(KeiConfig.themeColor(), DEFAULT_ACCENT);
        } catch (RuntimeException e) {
            return DEFAULT_ACCENT;
        }
    }

    public static int brightAccent() {
        return KeiColors.mix(accent(), 0xFFFFFFFF, 0.28);
    }

    public static int softAccent() {
        return KeiColors.mix(accent(), 0xFFFFFFFF, 0.62);
    }

    public static int selectedBg() {
        return KeiColors.mix(accent(), 0xFF1B1318, 0.22);
    }

    public static ResourceLocation fontId() {
        try {
            return "droid".equals(KeiConfig.fontId()) ? FONT_SANS : FONT_DEFAULT;
        } catch (RuntimeException e) {
            return FONT_DEFAULT;
        }
    }

    public static Style style() {
        return Style.EMPTY.withFont(fontId());
    }

    public static Component literal(String text) {
        return Component.literal(text == null ? "" : text).withStyle(style());
    }

    public static Component translatable(String key, Object... args) {
        return Component.translatable(key, args).withStyle(style());
    }

    public static float scale() {
        try {
            return Math.max(0.8f, Math.min(1.4f, KeiConfig.fontSize() / 100.0f));
        } catch (RuntimeException e) {
            return 1.0f;
        }
    }

    public static int lineHeight() {
        return Math.max(10, Math.round(11.0f * scale()));
    }

    public static int textWidth(Font font, String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        return Math.round(font.width(literal(text)) * scale());
    }

    public static int textWidth(Font font, FormattedText text) {
        if (text == null) {
            return 0;
        }
        return Math.round(font.width(text) * scale());
    }

    public static int unscaledWidth(Font font, String text) {
        return text == null ? 0 : font.width(literal(text));
    }

    public static void draw(GuiGraphics graphics, Font font, String text, float x, float y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return;
        }
        drawComponent(graphics, font, literal(text), x, y, color, shadow);
    }

    public static void drawComponent(GuiGraphics graphics, Font font, Component component, float x, float y,
                                     int color, boolean shadow) {
        if (component == null) {
            return;
        }
        float s = scale();
        if (Math.abs(s - 1.0f) < 0.001f) {
            graphics.drawString(font, component, Math.round(x), Math.round(y), color, shadow);
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(s, s, 1.0f);
        graphics.drawString(font, component, 0, 0, color, shadow);
        graphics.pose().popPose();
    }

    public static void drawSequence(GuiGraphics graphics, Font font, FormattedCharSequence sequence, float x, float y,
                                    int color) {
        if (sequence == null) {
            return;
        }
        float s = scale();
        if (Math.abs(s - 1.0f) < 0.001f) {
            graphics.drawString(font, sequence, Math.round(x), Math.round(y), color);
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(s, s, 1.0f);
        graphics.drawString(font, sequence, 0, 0, color);
        graphics.pose().popPose();
    }

    public static List<FormattedCharSequence> split(Font font, Component component, int maxPixelWidth) {
        int unscaled = Math.max(1, (int) (maxPixelWidth / scale()));
        return font.split(component, unscaled);
    }

    public static List<FormattedCharSequence> split(Font font, String text, int maxPixelWidth) {
        return split(font, literal(text), maxPixelWidth);
    }

    public static List<String> wrapPlain(Font font, String text, int maxPixelWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            lines.add("");
            return lines;
        }
        int unscaledLimit = Math.max(1, (int) (maxPixelWidth / scale()));
        for (String paragraph : text.split("\n", -1)) {
            if (paragraph.isEmpty()) {
                lines.add("");
                continue;
            }
            StringBuilder current = new StringBuilder();
            for (int i = 0; i < paragraph.length(); ) {
                int cp = paragraph.codePointAt(i);
                String ch = new String(Character.toChars(cp));
                i += Character.charCount(cp);
                if (font.width(literal(current + ch)) > unscaledLimit && current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                current.append(ch);
            }
            if (current.length() > 0) {
                lines.add(current.toString());
            }
        }
        return lines;
    }
}
