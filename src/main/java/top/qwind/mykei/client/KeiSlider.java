package top.qwind.mykei.client;

import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

public class KeiSlider extends AbstractWidget {
    private static final int THUMB_WIDTH = 8;
    private static final int THUMB_HEIGHT = 16;
    private static final int TRACK_HEIGHT = 4;

    private final int min;
    private final int max;
    private final int step;
    private final IntConsumer onChange;
    private int value;
    private boolean dragging;

    public KeiSlider(int x, int y, int width, int height, int min, int max, int step, int initial,
                     IntConsumer onChange) {
        super(x, y, width, height, Component.empty());
        this.min = min;
        this.max = Math.max(min, max);
        this.step = Math.max(1, step);
        this.value = KeiSliderMath.snapValue(initial, this.min, this.max, this.step);
        this.onChange = onChange;
    }

    public int value() {
        return value;
    }

    public void setValue(int newValue) {
        this.value = KeiSliderMath.snapValue(newValue, min, max, step);
    }

    private int usableWidth() {
        return Math.max(1, getWidth() - THUMB_WIDTH);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        dragging = true;
        updateFromMouse(mouseX);
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        if (dragging) {
            updateFromMouse(mouseX);
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateFromMouse(double mouseX) {
        int next = KeiSliderMath.snap(mouseX, getX(), usableWidth(), min, max, step);
        if (next != value) {
            value = next;
            if (onChange != null) {
                onChange.accept(value);
            }
        }
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean screenDragging = minecraft != null && minecraft.screen != null && minecraft.screen.isDragging();
        if (dragging && !screenDragging) {
            dragging = false;
        }
        if (!active) {
            dragging = false;
        }
        int x = getX();
        int y = getY();
        int trackY = y + (getHeight() - TRACK_HEIGHT) / 2;
        double ratio = max > min ? (double) (value - min) / (max - min) : 0.0;
        int thumbX = x + (int) Math.round(ratio * usableWidth());
        int thumbY = y + (getHeight() - THUMB_HEIGHT) / 2;

        graphics.fill(x, trackY, x + getWidth(), trackY + TRACK_HEIGHT, KeiTheme.surface());
        graphics.fill(x, trackY, thumbX + THUMB_WIDTH / 2, trackY + TRACK_HEIGHT, KeiTheme.accent());

        boolean highlighted = active && (dragging || isHovered() || isFocused());
        int border = !active ? KeiTheme.border() : (highlighted ? KeiTheme.accentBright() : KeiTheme.accent());
        int thumbX2 = thumbX + THUMB_WIDTH;
        int thumbY2 = thumbY + THUMB_HEIGHT;
        graphics.fill(thumbX, thumbY, thumbX2, thumbY2, KeiTheme.card());
        graphics.fill(thumbX, thumbY, thumbX2, thumbY + 1, border);
        graphics.fill(thumbX, thumbY2 - 1, thumbX2, thumbY2, border);
        graphics.fill(thumbX, thumbY, thumbX + 1, thumbY2, border);
        graphics.fill(thumbX2 - 1, thumbY, thumbX2, thumbY2, border);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
