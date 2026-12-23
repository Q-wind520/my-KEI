package top.qwind.mykei.client;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

public class KeiSwitch extends AbstractWidget {
    private final Consumer<Boolean> onChange;
    private boolean value;

    public KeiSwitch(int x, int y, int width, int height, boolean initial, Component message,
                     Consumer<Boolean> onChange) {
        super(x, y, width, height, message == null ? Component.empty() : message);
        this.value = initial;
        this.onChange = onChange;
    }

    public boolean value() {
        return value;
    }

    public void setValue(boolean value) {
        this.value = value;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        value = !value;
        if (onChange != null) {
            onChange.accept(value);
        }
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean highlighted = active && (isHovered() || isFocused());
        int fill = !active ? KeiTheme.surface() : (value ? KeiTheme.accent() : KeiTheme.surface());
        int border = !active ? KeiTheme.border()
                : (highlighted ? KeiTheme.accentBright() : (value ? KeiTheme.accentBright() : KeiTheme.border()));
        graphics.fill(x, y, x + w, y + h, fill);
        graphics.fill(x, y, x + w, y + 1, border);
        graphics.fill(x, y + h - 1, x + w, y + h, border);
        graphics.fill(x, y, x + 1, y + h, border);
        graphics.fill(x + w - 1, y, x + w, y + h, border);

        int knobSize = Math.max(4, Math.min(h - 4, 12));
        int knobX = value ? x + w - knobSize - 2 : x + 2;
        int knobY = y + (h - knobSize) / 2;
        int knobColor = !active ? KeiTheme.textDim()
                : (value ? KeiTheme.onAccent() : (highlighted ? KeiTheme.textMuted() : KeiTheme.textDim()));
        graphics.fill(knobX, knobY, knobX + knobSize, knobY + knobSize, knobColor);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
