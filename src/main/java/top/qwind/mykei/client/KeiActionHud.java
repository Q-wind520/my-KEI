package top.qwind.mykei.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import top.qwind.mykei.action.ActionController;

public final class KeiActionHud {
    private KeiActionHud() {
    }

    public static void render(GuiGraphics graphics, int width) {
        render(graphics, width, 8);
    }

    public static void render(GuiGraphics graphics, int width, int top) {
        ActionController controller = KeiService.actionController();
        if (controller == null || !controller.isActive()) {
            return;
        }
        ActionController.ActionToken active = controller.active();
        if (active == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        String full = I18n.get("kei.action.hud", active.preview() == null ? "" : active.preview());
        int maxWidth = Math.max(80, width - 24);
        String text = full;
        boolean truncated = false;
        while (text.length() > 4 && KeiAppearance.textWidth(font, text + "...") > maxWidth) {
            text = text.substring(0, text.length() - 1);
            truncated = true;
        }
        if (truncated) {
            text = text + "...";
        }
        int textW = KeiAppearance.textWidth(font, text);
        int x = Math.max(4, (width - textW) / 2 - 6);
        int y = Math.max(4, top);
        int h = Math.max(14, KeiAppearance.lineHeight() + 4);
        graphics.fill(x, y, x + textW + 12, y + h, KeiTheme.hudBg());
        graphics.fill(x, y, x + textW + 12, y + 1, KeiTheme.accent());
        KeiAppearance.draw(graphics, font, text, x + 6, y + 2, KeiTheme.text(), true);
    }
}
