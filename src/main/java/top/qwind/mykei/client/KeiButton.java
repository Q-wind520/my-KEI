package top.qwind.mykei.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import top.qwind.mykei.config.KeiColors;

public class KeiButton extends Button {
    public enum Variant {
        PRIMARY, SECONDARY, DANGER, GHOST, TAB, OPTION
    }

    private final Variant variant;
    private boolean selected;
    private boolean pressed;

    public KeiButton(int x, int y, int width, int height, Component message, OnPress onPress, Variant variant) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.variant = variant == null ? Variant.SECONDARY : variant;
    }

    public Variant variant() {
        return variant;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    public boolean isSelected() {
        return selected;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (handled) {
            pressed = true;
        }
        return handled;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        pressed = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean screenDragging = minecraft != null && minecraft.screen != null && minecraft.screen.isDragging();
        if (pressed && (!screenDragging || !isHovered())) {
            pressed = false;
        }
        if (!active) {
            pressed = false;
        }
        draw(graphics, minecraft.font, getX(), getY(), getWidth(), getHeight(), getMessage(),
                variant, selected, active && isHovered(), active && pressed && screenDragging, active, isFocused());
    }

    public static void draw(GuiGraphics graphics, Font font, int x, int y, int w, int h, Component label,
                            Variant variant, boolean selected, boolean hovered, boolean pressed,
                            boolean enabled, boolean focused) {
        if (w <= 0 || h <= 0) {
            return;
        }
        Variant v = variant == null ? Variant.SECONDARY : variant;
        int fill = 0;
        int border = 0;
        int textColor = KeiTheme.text();
        boolean indicator = false;

        switch (v) {
            case PRIMARY -> {
                if (!enabled) {
                    fill = KeiTheme.surface();
                    border = KeiTheme.border();
                    textColor = KeiTheme.textDim();
                } else {
                    fill = pressed ? KeiColors.mix(KeiTheme.accent(), 0xFF1B1318, 0.18)
                            : hovered ? KeiTheme.accentBright() : KeiTheme.accent();
                    border = focused ? KeiTheme.accentBright() : KeiTheme.accentBright();
                    textColor = KeiTheme.onAccentFor(fill);
                }
            }
            case SECONDARY -> {
                if (!enabled) {
                    fill = KeiTheme.surface();
                    border = KeiTheme.border();
                    textColor = KeiTheme.textDim();
                } else {
                    fill = pressed ? KeiTheme.surfaceActive()
                            : hovered ? KeiTheme.surfaceHover() : KeiTheme.surface();
                    border = focused ? KeiTheme.accentBright() : (hovered ? KeiTheme.accent() : KeiTheme.border());
                    textColor = KeiTheme.text();
                }
            }
            case DANGER -> {
                if (!enabled) {
                    fill = KeiTheme.surface();
                    border = KeiTheme.border();
                    textColor = KeiTheme.textDim();
                } else {
                    fill = pressed ? KeiTheme.withUiOpacity(KeiColors.mix(KeiTheme.danger(), 0xFF1B1318, 0.35))
                            : hovered ? KeiTheme.withUiOpacity(KeiColors.mix(KeiTheme.danger(), 0xFF1B1318, 0.22))
                            : KeiTheme.surface();
                    border = focused ? KeiTheme.accentBright() : KeiTheme.danger();
                    textColor = KeiTheme.danger();
                }
            }
            case GHOST -> {
                if (!enabled) {
                    textColor = KeiTheme.textDim();
                } else {
                    fill = pressed ? KeiTheme.surfaceActive() : (hovered ? KeiTheme.surfaceHover() : 0);
                    border = focused ? KeiTheme.accentBright() : 0;
                    textColor = hovered || focused ? KeiTheme.text() : KeiTheme.textMuted();
                }
            }
            case TAB -> {
                if (!enabled) {
                    textColor = KeiTheme.textDim();
                } else {
                    fill = selected ? KeiTheme.selectedBg()
                            : pressed ? KeiTheme.surfaceActive()
                            : hovered ? KeiTheme.surface() : 0;
                    border = focused && !selected ? KeiTheme.accentBright() : 0;
                    textColor = selected ? KeiTheme.accentBright()
                            : (hovered || focused ? KeiTheme.text() : KeiTheme.textMuted());
                    indicator = selected;
                }
            }
            case OPTION -> {
                if (!enabled) {
                    fill = KeiTheme.card();
                    border = KeiTheme.border();
                    textColor = KeiTheme.textDim();
                } else if (selected) {
                    fill = pressed ? KeiTheme.withUiOpacity(KeiColors.mix(KeiTheme.accent(), 0xFF1B1318, 0.32))
                            : KeiTheme.selectedBg();
                    border = focused || hovered ? KeiTheme.accentBright() : KeiTheme.accent();
                    textColor = KeiTheme.accentBright();
                } else {
                    fill = pressed ? KeiTheme.surfaceActive() : (hovered ? KeiTheme.surface() : KeiTheme.card());
                    border = focused ? KeiTheme.accentBright() : (hovered ? KeiTheme.accent() : KeiTheme.border());
                    textColor = hovered || focused ? KeiTheme.text() : KeiTheme.textMuted();
                }
            }
        }

        if ((fill >>> 24) != 0) {
            graphics.fill(x, y, x + w, y + h, fill);
        }
        if ((border >>> 24) != 0) {
            graphics.fill(x, y, x + w, y + 1, border);
            graphics.fill(x, y + h - 1, x + w, y + h, border);
            graphics.fill(x, y, x + 1, y + h, border);
            graphics.fill(x + w - 1, y, x + w, y + h, border);
        }
        if (indicator) {
            graphics.fill(x, y + h - 2, x + w, y + h, KeiTheme.accent());
        }

        String text = label == null ? "" : label.getString();
        int maxTextWidth = textWidthBudget(w, h, v);
        text = truncate(font, text, maxTextWidth);
        int textWidth = KeiAppearance.textWidth(font, text);
        int textX = x + Math.max(1, (w - textWidth) / 2);
        int textY = y + Math.max(1, (h - KeiAppearance.lineHeight()) / 2);
        KeiAppearance.draw(graphics, font, text, textX, textY, textColor, true);
    }

    public static int textWidthBudget(int w, int h, Variant variant) {
        int padding = w < 48 || h <= 18 ? 2 : (h <= 20 || variant == Variant.TAB || variant == Variant.GHOST ? 4 : 6);
        return Math.max(1, w - padding * 2);
    }

    private static String truncate(Font font, String text, int maxWidth) {
        if (text == null || text.isEmpty() || KeiAppearance.textWidth(font, text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String suffix = "...";
        if (KeiAppearance.textWidth(font, suffix) > maxWidth) {
            return "";
        }
        String value = text;
        while (!value.isEmpty() && KeiAppearance.textWidth(font, value + suffix) > maxWidth) {
            value = value.substring(0, value.length() - 1);
        }
        return value + suffix;
    }
}
