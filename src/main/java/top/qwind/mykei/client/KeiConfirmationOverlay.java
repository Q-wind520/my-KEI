package top.qwind.mykei.client;

import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraftforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;
import top.qwind.mykei.tool.ConfirmationResult;

public final class KeiConfirmationOverlay {
    private static final java.util.Set<Integer> SWALLOW_RELEASES =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<Integer> SWALLOW_KEYS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final int COLOR_PANEL = 0xFF140E13;
    private static final int COLOR_TEXT = 0xFFF8ECEE;
    private static final int COLOR_MUTED = 0xFFC9AEAF;
    private static final int COLOR_PATH_BG = 0xFF2D1A20;
    private static final int COLOR_WARNING = 0xFFFF8C8C;

    private KeiConfirmationOverlay() {
    }

    public static boolean isShowingOverlay() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return false;
        }
        KeiChatController controller = KeiService.controllerIfCreated();
        return isOverlayEligible(minecraft.screen)
                && controller != null && controller.pendingConfirmation() != null;
    }

    public static boolean isOverlayEligible(Object screen) {
        return screen != null && !(screen instanceof KeiScreen);
    }

    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!isShowingOverlay()) {
            return;
        }
        KeiChatController controller = KeiService.controllerIfCreated();
        if (controller == null) {
            return;
        }
        KeiChatController.ConfirmationPrompt pending = controller.pendingConfirmation();
        if (pending == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        ConfirmationOverlayLayout.Layout layout = ConfirmationOverlayLayout.compute(width, height, pending.allowSession());
        GuiGraphics graphics = event.getGuiGraphics();
        graphics.fill(0, 0, width, height, 0x99000000);
        ConfirmationOverlayLayout.Rect panel = layout.panel();
        int accent = pending.allowSession() ? KeiAppearance.accent() : COLOR_WARNING;
        graphics.fill(panel.x(), panel.y(), panel.x() + panel.w(), panel.y() + panel.h(), COLOR_PANEL);
        graphics.fill(panel.x(), panel.y(), panel.x() + panel.w(), panel.y() + 1, accent);
        graphics.fill(panel.x(), panel.y() + panel.h() - 1, panel.x() + panel.w(), panel.y() + panel.h(), accent);
        graphics.fill(panel.x(), panel.y(), panel.x() + 1, panel.y() + panel.h(), accent);
        graphics.fill(panel.x() + panel.w() - 1, panel.y(), panel.x() + panel.w(), panel.y() + panel.h(), accent);

        int x = panel.x() + Math.max(4, (panel.w() - layout.textWidth()) / 2);
        int textW = layout.textWidth();
        int y = layout.textTop();
        String title = I18n.get("kei.confirm.title", pending.toolName());
        KeiAppearance.draw(graphics, minecraft.font, title, x, y, accent, true);
        y += KeiAppearance.lineHeight() + 2;
        int buttonTop = layout.allowOnce().y();
        String summary = pending.summary() == null ? "" : pending.summary();
        List<String> summaryLines = KeiAppearance.wrapPlain(minecraft.font, summary, textW);
        int maxLines = Math.max(1, (buttonTop - y) / Math.max(1, KeiAppearance.lineHeight()) - (pending.allowSession() ? 1 : 2));
        for (int i = 0; i < summaryLines.size() && i < maxLines; i++) {
            String line = summaryLines.get(i);
            if (i == maxLines - 1 && summaryLines.size() > maxLines) {
                line = line + "...";
            }
            KeiAppearance.draw(graphics, minecraft.font, line, x, y, COLOR_TEXT, true);
            y += KeiAppearance.lineHeight();
            if (y > buttonTop - KeiAppearance.lineHeight()) {
                break;
            }
        }
        if (!pending.allowSession()) {
            int warnY = Math.max(y, buttonTop - KeiAppearance.lineHeight() - 2);
            String warning = I18n.get("kei.confirm.operator_warning");
            KeiAppearance.draw(graphics, minecraft.font, truncate(minecraft, warning, textW), x, warnY, COLOR_WARNING, true);
        }

        int mouseX = event.getMouseX();
        int mouseY = event.getMouseY();
        drawButton(graphics, minecraft, layout.allowOnce(), I18n.get("kei.button.allow_once"), mouseX, mouseY, accent);
        if (layout.showAllowSession()) {
            drawButton(graphics, minecraft, layout.allowSession(), I18n.get("kei.button.allow_session"), mouseX, mouseY, accent);
        }
        drawButton(graphics, minecraft, layout.deny(), I18n.get("kei.button.deny"), mouseX, mouseY, accent);
    }

    private static String truncate(Minecraft minecraft, String text, int width) {
        if (KeiAppearance.textWidth(minecraft.font, text) <= width) {
            return text;
        }
        String value = text;
        while (value.length() > 1 && KeiAppearance.textWidth(minecraft.font, value + "...") > width) {
            value = value.substring(0, value.length() - 1);
        }
        return value + "...";
    }

    private static void drawButton(GuiGraphics graphics, Minecraft minecraft, ConfirmationOverlayLayout.Rect rect,
                                   String label, int mouseX, int mouseY, int accent) {
        if (rect.w() <= 0 || rect.h() <= 0) {
            return;
        }
        boolean hovered = rect.contains(mouseX, mouseY);
        graphics.fill(rect.x(), rect.y(), rect.x() + rect.w(), rect.y() + rect.h(),
                hovered ? 0xFF3E2831 : COLOR_PATH_BG);
        int border = hovered ? accent : 0xFF4A2E38;
        graphics.fill(rect.x(), rect.y(), rect.x() + rect.w(), rect.y() + 1, border);
        graphics.fill(rect.x(), rect.y() + rect.h() - 1, rect.x() + rect.w(), rect.y() + rect.h(), border);
        graphics.fill(rect.x(), rect.y(), rect.x() + 1, rect.y() + rect.h(), border);
        graphics.fill(rect.x() + rect.w() - 1, rect.y(), rect.x() + rect.w(), rect.y() + rect.h(), border);
        String text = truncate(minecraft, label, Math.max(1, rect.w() - 4));
        int tw = KeiAppearance.textWidth(minecraft.font, text);
        KeiAppearance.draw(graphics, minecraft.font, text, rect.x() + Math.max(1, (rect.w() - tw) / 2),
                rect.y() + Math.max(1, (rect.h() - KeiAppearance.lineHeight()) / 2), COLOR_TEXT, true);
    }

    public static boolean handleMousePressed(double mouseX, double mouseY, int button) {
        if (!isShowingOverlay()) {
            return false;
        }
        SWALLOW_RELEASES.add(button);
        if (button != 0) {
            return true;
        }
        KeiChatController controller = KeiService.controllerIfCreated();
        if (controller == null) {
            return true;
        }
        KeiChatController.ConfirmationPrompt pending = controller.pendingConfirmation();
        if (pending == null) {
            return true;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        ConfirmationOverlayLayout.Layout layout = ConfirmationOverlayLayout.compute(width, height, pending.allowSession());
        int mx = (int) Math.round(mouseX);
        int my = (int) Math.round(mouseY);
        if (layout.allowOnce().contains(mx, my)) {
            controller.resolveConfirmation(ConfirmationResult.ALLOW_ONCE);
        } else if (layout.showAllowSession() && layout.allowSession().contains(mx, my)) {
            controller.resolveConfirmation(ConfirmationResult.ALLOW_SESSION);
        } else if (layout.deny().contains(mx, my)) {
            controller.resolveConfirmation(ConfirmationResult.DENY);
        }
        return true;
    }

    public static boolean handleMouseReleased(int button) {
        if (isShowingOverlay()) {
            SWALLOW_RELEASES.remove(button);
            return true;
        }
        return SWALLOW_RELEASES.remove(button);
    }

    public static boolean handleMouseDragged() {
        return isShowingOverlay();
    }

    public static boolean handleKeyPressed(int keyCode) {
        if (!isShowingOverlay()) {
            return false;
        }
        SWALLOW_KEYS.add(keyCode);
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            KeiChatController controller = KeiService.controllerIfCreated();
            if (controller != null) {
                controller.resolveConfirmation(ConfirmationResult.DENY);
            }
        }
        return true;
    }

    public static boolean handleKeyReleased(int keyCode) {
        if (isShowingOverlay()) {
            SWALLOW_KEYS.remove(keyCode);
            return true;
        }
        return SWALLOW_KEYS.remove(keyCode);
    }
}
