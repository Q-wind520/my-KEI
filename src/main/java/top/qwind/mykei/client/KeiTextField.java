package top.qwind.mykei.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class KeiTextField extends EditBox {
    private static final int HORIZONTAL_INSET = 4;
    private static final int TEXT_HEIGHT = 8;

    public KeiTextField(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        setBordered(false);
        setTextColor(KeiTheme.text());
        setTextColorUneditable(KeiTheme.textDim());
    }

    @Override
    public int getInnerWidth() {
        return Math.max(1, getWidth() - HORIZONTAL_INSET * 2);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        super.onClick(mouseX - HORIZONTAL_INSET, mouseY);
    }

    @Override
    public int getScreenX(int position) {
        return super.getScreenX(position) + HORIZONTAL_INSET;
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int border = isFocused() ? KeiTheme.accent()
                : (isHovered() ? KeiTheme.accentSoft() : KeiTheme.border());
        int x = getX();
        int y = getY();
        int x2 = x + getWidth();
        int y2 = y + getHeight();
        graphics.fill(x, y, x2, y2, KeiTheme.card());
        graphics.fill(x, y, x2, y + 1, border);
        graphics.fill(x, y2 - 1, x2, y2, border);
        graphics.fill(x, y, x + 1, y2, border);
        graphics.fill(x2 - 1, y, x2, y2, border);

        float verticalInset = Math.max(0, (getHeight() - TEXT_HEIGHT) / 2.0f);
        graphics.pose().pushPose();
        graphics.pose().translate(HORIZONTAL_INSET, verticalInset, 0);
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }
}
