package top.qwind.mykei.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class KeiTextField extends EditBox {
    public KeiTextField(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        setBordered(false);
        setTextColor(KeiTheme.text());
        setTextColorUneditable(KeiTheme.textDim());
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
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
    }
}
