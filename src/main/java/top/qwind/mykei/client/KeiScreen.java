package top.qwind.mykei.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;
import top.qwind.mykei.config.KeiConfig;
import top.qwind.mykei.session.ChatSession;
import top.qwind.mykei.session.SessionMessage;
import top.qwind.mykei.tool.ConfirmationResult;

public final class KeiScreen extends Screen {
    // Theme accent: #FDA1A0 with a warm dark plum base.
    private static final int COLOR_BG = 0xF2100D12;
    private static final int COLOR_SIDE_PANEL = 0xFF140E13;
    private static final int COLOR_HEADER_TOP = 0xFF2E1D25;
    private static final int COLOR_HEADER_BOTTOM = 0xFF1C1318;
    private static final int COLOR_BORDER = 0xFF4A2E38;
    private static final int COLOR_SELECTED = 0xFF422631;
    private static final int COLOR_ACCENT = 0xFFFDA1A0;
    private static final int COLOR_USER = 0xFFFFD5D3;
    private static final int COLOR_ASSISTANT = 0xFFFFE4E2;
    private static final int COLOR_TOOL = 0xFFCCAEAF;
    private static final int COLOR_TEXT = 0xFFF8ECEE;
    private static final int COLOR_MUTED = 0xFFC9AEAF;
    private static final int COLOR_CARD = 0xFF2D1A20;
    private static final int COLOR_CARD_BORDER = 0xFFFDA1A0;
    private static final int COLOR_CARD_TITLE = 0xFFFFC8C6;
    private static final int ROW_H = 22;
    private static final int LINE_H = 11;

    private record SessionRow(int x, int y, int w, int h, String id) {
    }

    private record ChatLine(FormattedCharSequence sequence, int color) {
    }

    private KeiChatController controller;
    private EditBox input;
    private Button sendButton;
    private Button stopButton;
    private Button newButton;
    private Button deleteButton;
    private Button allowOnceButton;
    private Button allowSessionButton;
    private Button denyButton;

    private final List<SessionRow> sessionRows = new ArrayList<>();
    private final KeiSidebarCollector sidebarCollector = new KeiSidebarCollector();
    private int scrollOffset;
    private int maxScroll;
    private int sidebarW;
    private int rightSidebarW;
    private int chatX;
    private int chatY;
    private int chatW;
    private int chatBottom;

    public KeiScreen() {
        super(Component.literal("KEI OS"));
    }

    @Override
    protected void init() {
        this.controller = KeiService.controller();
        this.sidebarW = Math.max(112, Math.min(150, this.width / 5));
        this.rightSidebarW = Math.max(150, Math.min(220, this.width * 33 / 100));
        int pad = 10;
        this.chatX = sidebarW + pad;
        this.chatY = 36;
        int rightStart = this.width - rightSidebarW;
        this.chatW = Math.max(90, rightStart - pad - chatX);
        int inputY = this.height - 30;
        this.chatBottom = inputY - 8;

        this.input = new EditBox(this.font, chatX + 6, inputY, Math.max(50, chatW - 96), 20,
                Component.translatable("kei.input.placeholder"));
        this.input.setHint(Component.translatable("kei.input.hint"));
        this.input.setMaxLength(2000);
        this.addRenderableWidget(this.input);
        this.setInitialFocus(this.input);

        this.sendButton = this.addRenderableWidget(Button.builder(Component.translatable("kei.button.send"), b -> submit())
                .bounds(chatX + chatW - 90, inputY, 44, 20).build());
        this.stopButton = this.addRenderableWidget(Button.builder(Component.translatable("kei.button.stop"), b -> controller.stop())
                .bounds(chatX + chatW - 44, inputY, 44, 20).build());

        this.newButton = this.addRenderableWidget(Button.builder(Component.translatable("kei.button.new_chat"), b -> {
            controller.newSession();
            scrollOffset = 0;
        }).bounds(8, this.height - 58, sidebarW - 16, 20).build());
        this.deleteButton = this.addRenderableWidget(Button.builder(Component.translatable("kei.button.delete_chat"), b -> {
            controller.deleteCurrentSession();
            scrollOffset = 0;
        }).bounds(8, this.height - 34, sidebarW - 16, 20).build());

        int cardY = inputY - 68;
        int gap = 6;
        int total = Math.max(120, chatW - 20);
        int buttonW = Math.max(36, (total - gap * 2) / 3);
        int buttonX = chatX + 10;
        int buttonY = cardY + 34;
        Component onceLabel = Component.translatable(buttonW < 72 ? "kei.button.once" : "kei.button.allow_once");
        Component sessionLabel = Component.translatable(buttonW < 72 ? "kei.button.session" : "kei.button.allow_session");
        this.allowOnceButton = this.addRenderableWidget(Button.builder(onceLabel, b ->
                controller.resolveConfirmation(ConfirmationResult.ALLOW_ONCE))
                .bounds(buttonX, buttonY, buttonW, 18).build());
        this.allowSessionButton = this.addRenderableWidget(Button.builder(sessionLabel, b ->
                controller.resolveConfirmation(ConfirmationResult.ALLOW_SESSION))
                .bounds(buttonX + buttonW + gap, buttonY, buttonW, 18).build());
        this.denyButton = this.addRenderableWidget(Button.builder(Component.translatable("kei.button.deny"), b ->
                controller.resolveConfirmation(ConfirmationResult.DENY))
                .bounds(buttonX + (buttonW + gap) * 2, buttonY, buttonW, 18).build());
        this.allowOnceButton.visible = false;
        this.allowSessionButton.visible = false;
        this.denyButton.visible = false;
    }

    @Override
    public void tick() {
        super.tick();
        if (controller == null) {
            return;
        }
        boolean busy = controller.isRunning();
        if (sendButton != null) {
            sendButton.active = !busy;
            stopButton.active = busy;
            newButton.active = !busy;
            deleteButton.active = !busy;
        }
        boolean pending = controller.pendingConfirmation() != null;
        allowOnceButton.visible = pending;
        allowSessionButton.visible = pending;
        denyButton.visible = pending;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int rightStart = this.width - rightSidebarW;
        graphics.fill(0, 0, this.width, this.height, COLOR_BG);
        graphics.fill(0, 30, sidebarW, this.height, COLOR_SIDE_PANEL);
        graphics.fill(rightStart, 30, this.width, this.height, COLOR_SIDE_PANEL);
        graphics.fillGradient(0, 0, this.width, 30, COLOR_HEADER_TOP, COLOR_HEADER_BOTTOM);
        graphics.fill(sidebarW, 30, sidebarW + 1, this.height, COLOR_BORDER);
        graphics.fill(rightStart - 1, 30, rightStart, this.height, COLOR_BORDER);
        graphics.fill(0, 29, this.width, 30, COLOR_ACCENT);

        graphics.drawString(this.font, "KEI OS", 10, 11, COLOR_ACCENT, true);
        String status = "● " + localizedStatus();
        int statusColor = controller != null && controller.isRunning() ? COLOR_ACCENT : COLOR_MUTED;
        int statusX = this.width - this.font.width(status) - 10;
        graphics.drawString(this.font, status, statusX, 11, statusColor, true);
        String meta = I18n.get("kei.header.meta", permissionLabel(safePermission()), safeModel());
        graphics.drawString(this.font, meta, Math.max(80, statusX - this.font.width(meta) - 14), 11, COLOR_MUTED);

        renderSidebar(graphics);
        renderChat(graphics);
        renderRightSidebar(graphics);
        renderConfirmation(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private String safePermission() {
        try {
            return KeiConfig.defaultPermission();
        } catch (RuntimeException e) {
            return "observe";
        }
    }

    private String safeModel() {
        try {
            return KeiConfig.model();
        } catch (RuntimeException e) {
            return "model";
        }
    }

    private String localizedStatus() {
        if (controller == null) {
            return I18n.get("kei.status.thinking");
        }
        if (!controller.isRunning()) {
            return I18n.get("kei.status.idle");
        }
        if (controller.isStopping()) {
            return I18n.get("kei.status.stopping");
        }
        if (controller.pendingConfirmation() != null) {
            return I18n.get("kei.status.confirmation");
        }
        String activity = controller.currentActivity();
        if (activity != null && !activity.isBlank()) {
            return I18n.get("kei.status.activity", activity);
        }
        return I18n.get("kei.status.thinking");
    }

    private static String permissionLabel(String permission) {
        String key = "kei.permission." + permission;
        return I18n.exists(key) ? I18n.get(key) : permission;
    }

    private void renderSidebar(GuiGraphics graphics) {
        graphics.drawString(this.font, I18n.get("kei.sidebar.sessions"), 10, 38, COLOR_ACCENT, true);
        sessionRows.clear();
        if (controller == null) {
            return;
        }
        List<ChatSession> sessions = controller.sessions();
        ChatSession current = controller.currentSession();
        int rowY = 52;
        int maxRows = Math.max(0, (this.height - rowY - 66) / ROW_H);
        for (int i = 0; i < sessions.size() && i < maxRows; i++) {
            ChatSession session = sessions.get(i);
            boolean selected = current != null && current.id().equals(session.id());
            int y = rowY + i * ROW_H;
            if (selected) {
                graphics.fill(6, y, this.sidebarW - 6, y + ROW_H - 2, COLOR_SELECTED);
                graphics.fill(6, y, 8, y + ROW_H - 2, COLOR_ACCENT);
            }
            String title = session.title() == null ? I18n.get("kei.chat.new_title") : session.title();
            if (ChatSession.DEFAULT_TITLE.equals(title)) {
                title = I18n.get("kei.chat.new_title");
            }
            while (this.font.width(title) > this.sidebarW - 24 && title.length() > 1) {
                title = title.substring(0, title.length() - 1);
            }
            graphics.drawString(this.font, title, 12, y + 6, selected ? 0xFFFFFFFF : COLOR_MUTED);
            sessionRows.add(new SessionRow(6, y, this.sidebarW - 12, ROW_H - 2, session.id()));
        }
    }

    private void renderChat(GuiGraphics graphics) {
        if (controller == null) {
            return;
        }
        List<ChatLine> lines = new ArrayList<>();
        for (SessionMessage message : controller.messages()) {
            String prefix;
            int color;
            if (SessionMessage.ROLE_USER.equals(message.role())) {
                prefix = I18n.get("kei.chat.prefix.user");
                color = COLOR_USER;
            } else if (SessionMessage.ROLE_ASSISTANT.equals(message.role())) {
                prefix = I18n.get("kei.chat.prefix.assistant");
                color = COLOR_ASSISTANT;
            } else {
                prefix = I18n.get("kei.chat.prefix.tool");
                color = COLOR_TOOL;
            }
            String text = prefix + (message.content() == null ? "" : message.content());
            for (FormattedCharSequence sequence : this.font.split(Component.literal(text), Math.max(60, chatW - 20))) {
                lines.add(new ChatLine(sequence, color));
            }
            lines.add(new ChatLine(null, color));
        }
        if (controller.isRunning()) {
            String status = I18n.get("kei.chat.activity", localizedStatus());
            for (FormattedCharSequence sequence : this.font.split(Component.literal(status), Math.max(60, chatW - 20))) {
                lines.add(new ChatLine(sequence, COLOR_ACCENT));
            }
        }
        if (lines.isEmpty()) {
            String hint = I18n.get("kei.chat.empty_hint");
            for (FormattedCharSequence sequence : this.font.split(Component.literal(hint), Math.max(60, chatW - 20))) {
                lines.add(new ChatLine(sequence, COLOR_MUTED));
            }
        }
        int visible = Math.max(1, (chatBottom - chatY) / LINE_H);
        int max = Math.max(0, lines.size() - visible);
        maxScroll = max;
        scrollOffset = Math.max(0, Math.min(scrollOffset, max));
        int start = Math.max(0, lines.size() - visible - scrollOffset);
        int end = Math.min(lines.size(), start + visible);
        graphics.enableScissor(chatX, chatY, chatX + chatW, chatBottom);
        int y = chatY + 2;
        for (int i = start; i < end; i++) {
            ChatLine line = lines.get(i);
            if (line.sequence() != null) {
                graphics.drawString(this.font, line.sequence(), chatX + 4, y, line.color());
            }
            y += LINE_H;
        }
        graphics.disableScissor();
        if (maxScroll > 0) {
            int trackTop = chatY + 4;
            int trackH = Math.max(20, chatBottom - trackTop - 4);
            int barH = Math.max(12, trackH * visible / Math.max(1, lines.size()));
            int barY = trackTop + (int) ((long) (trackH - barH) * (maxScroll - scrollOffset) / Math.max(1, maxScroll));
            graphics.fill(chatX + chatW - 4, barY, chatX + chatW - 1, barY + barH, COLOR_ACCENT);
        }
    }

    private void renderRightSidebar(GuiGraphics graphics) {
        int rightStart = this.width - rightSidebarW;
        if (rightStart <= 0) {
            return;
        }
        KeiSidebarCollector.Snapshot snapshot = sidebarCollector.sample();
        KeiMetricsTracker.TurnStats stats = controller == null ? null : controller.metrics();
        int textX = rightStart + 8;
        int textW = Math.max(40, rightSidebarW - 16);
        int y = 36;
        graphics.enableScissor(rightStart, 31, this.width, this.height - 4);
        y = drawSectionHeader(graphics, I18n.get("kei.sidebar.status"), textX, y, textW);
        if (stats != null) {
            y = drawWrapped(graphics, I18n.get("kei.status.context", stats.estimatedContextTokens(),
                    stats.historyMessages(), stats.contextChars()), textX, y, textW, COLOR_TEXT);
            int denom = stats.cacheHitTokens() + stats.cacheMissTokens();
            if (denom > 0) {
                String pct = String.format(Locale.ROOT, "%.1f", stats.cacheHitRate() * 100.0);
                y = drawWrapped(graphics, I18n.get("kei.status.kv", pct, stats.cacheHitTokens(), denom),
                        textX, y, textW, COLOR_TEXT);
            } else {
                y = drawWrapped(graphics, I18n.get("kei.status.kv_empty"), textX, y, textW, COLOR_MUTED);
            }
            String rate = String.format(Locale.ROOT, "%.1f", stats.avgTokensPerSecond());
            String duration = String.format(Locale.ROOT, "%.1f", stats.avgDurationMs() / 1000.0);
            String ttft = String.format(Locale.ROOT, "%.0f", stats.avgTtftMs());
            y = drawWrapped(graphics, I18n.get("kei.status.turns", rate, duration, ttft, stats.measuredTurns()),
                    textX, y, textW, COLOR_TEXT);
            y = drawWrapped(graphics, I18n.get("kei.status.sources", stats.historyMessages(),
                    stats.userMessages(), stats.assistantMessages(), stats.toolMessages()), textX, y, textW, COLOR_MUTED);
        }
        y += 4;
        y = drawSectionHeader(graphics, I18n.get("kei.sidebar.player"), textX, y, textW);
        KeiSidebarCollector.PlayerStatus player = snapshot.player();
        if (!player.inWorld()) {
            y = drawWrapped(graphics, I18n.get("kei.sidebar.not_in_world"), textX, y, textW, COLOR_MUTED);
        } else {
            y = drawWrapped(graphics, I18n.get("kei.player.name", player.name()), textX, y, textW, COLOR_MUTED);
            y = drawWrapped(graphics, I18n.get("kei.player.vitals",
                    formatNumber(player.health()), formatNumber(player.maxHealth()),
                    formatNumber(player.absorption()), player.armor(), player.food()), textX, y, textW, COLOR_TEXT);
            String selected = player.selectedItem() == null || player.selectedItem().isBlank()
                    ? I18n.get("kei.sidebar.empty") : player.selectedItem();
            y = drawWrapped(graphics, I18n.get("kei.player.inventory", player.usedSlots(), player.totalSlots(),
                    player.totalItems(), selected), textX, y, textW, COLOR_TEXT);
            y = drawWrapped(graphics, I18n.get("kei.player.position",
                    coordinate(player.x()), coordinate(player.y()), coordinate(player.z()), player.dimension()),
                    textX, y, textW, COLOR_TEXT);
            String facingKey = "kei.direction." + player.facing();
            String facing = I18n.exists(facingKey) ? I18n.get(facingKey) : player.facing();
            y = drawWrapped(graphics, I18n.get("kei.player.view", facing,
                    coordinate(player.yaw()), coordinate(player.pitch())), textX, y, textW, COLOR_TEXT);
        }
        y += 4;
        y = drawSectionHeader(graphics, I18n.get("kei.sidebar.system"), textX, y, textW);
        KeiSidebarCollector.SystemStatus system = snapshot.system();
        String na = I18n.get("kei.sidebar.not_available");
        String tpsText = system.tps() < 0 ? na : String.format(Locale.ROOT, "%.1f", system.tps());
        y = drawWrapped(graphics, I18n.get("kei.system.game", system.fps(), tpsText, system.onlinePlayers()),
                textX, y, textW, COLOR_TEXT);
        String loadText = system.cpuLoadPercent() < 0
                ? na : String.format(Locale.ROOT, "%.0f%%", system.cpuLoadPercent());
        y = drawWrapped(graphics, I18n.get("kei.system.cpu", system.cpuName(), system.cpuCores(), loadText),
                textX, y, textW, COLOR_TEXT);
        y = drawWrapped(graphics, I18n.get("kei.system.gpu", system.gpuName()), textX, y, textW, COLOR_TEXT);
        String ramPercent = system.systemRamTotal() > 0
                ? String.format(Locale.ROOT, "%.0f", system.systemRamUsed() * 100.0 / system.systemRamTotal())
                : na;
        y = drawWrapped(graphics, I18n.get("kei.system.memory",
                KeiSidebarCollector.formatBytes(system.systemRamUsed()),
                KeiSidebarCollector.formatBytes(system.systemRamTotal()), ramPercent,
                KeiSidebarCollector.formatBytes(system.javaUsed()),
                KeiSidebarCollector.formatBytes(system.javaMax())), textX, y, textW, COLOR_TEXT);
        graphics.disableScissor();
    }

    private int drawSectionHeader(GuiGraphics graphics, String title, int x, int y, int width) {
        if (y + LINE_H > this.height - 6) {
            return y;
        }
        graphics.drawString(this.font, title, x, y, COLOR_ACCENT, true);
        graphics.fill(x, y + LINE_H - 1, x + width, y + LINE_H, COLOR_BORDER);
        return y + LINE_H + 2;
    }

    private int drawWrapped(GuiGraphics graphics, String text, int x, int y, int width, int color) {
        if (text == null || text.isEmpty()) {
            return y;
        }
        for (FormattedCharSequence sequence : this.font.split(Component.literal(text), Math.max(24, width))) {
            if (y + LINE_H > this.height - 4) {
                return y;
            }
            graphics.drawString(this.font, sequence, x, y, color);
            y += LINE_H;
        }
        return y;
    }

    private static String formatNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.05) {
            return Long.toString(Math.round(value));
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String coordinate(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private void renderConfirmation(GuiGraphics graphics) {
        if (controller == null) {
            return;
        }
        KeiChatController.ConfirmationPrompt pending = controller.pendingConfirmation();
        if (pending == null) {
            return;
        }
        int cardY = this.height - 30 - 68;
        int cardH = 60;
        graphics.fill(chatX, cardY, chatX + chatW, cardY + cardH, COLOR_CARD);
        graphics.fill(chatX, cardY, chatX + chatW, cardY + 1, COLOR_CARD_BORDER);
        graphics.fill(chatX, cardY + cardH - 1, chatX + chatW, cardY + cardH, COLOR_CARD_BORDER);
        graphics.fill(chatX, cardY, chatX + 1, cardY + cardH, COLOR_CARD_BORDER);
        graphics.fill(chatX + chatW - 1, cardY, chatX + chatW, cardY + cardH, COLOR_CARD_BORDER);
        String title = I18n.get("kei.confirm.title", pending.toolName());
        graphics.drawString(this.font, title, chatX + 10, cardY + 8, COLOR_CARD_TITLE, true);
        String summary = pending.summary() == null ? "" : pending.summary();
        int maxSummaryWidth = Math.max(40, chatW - 24);
        if (this.font.width(summary) > maxSummaryWidth) {
            while (summary.length() > 1 && this.font.width(summary + "...") > maxSummaryWidth) {
                summary = summary.substring(0, summary.length() - 1);
            }
            summary = summary + "...";
        }
        graphics.drawString(this.font, summary, chatX + 10, cardY + 20, COLOR_TEXT);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                && input != null && input.isFocused()) {
            submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && controller != null) {
            for (SessionRow row : sessionRows) {
                if (mouseX >= row.x() && mouseX <= row.x() + row.w() && mouseY >= row.y() && mouseY <= row.y() + row.h()) {
                    if (controller.selectSession(row.id())) {
                        scrollOffset = 0;
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (mouseX >= chatX && mouseX <= chatX + chatW && mouseY >= chatY && mouseY <= chatBottom) {
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset + (int) Math.round(scrollY * 3)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollY);
    }

    private void submit() {
        if (controller == null || input == null || controller.isRunning()) {
            return;
        }
        String text = input.getValue();
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        input.setValue("");
        scrollOffset = 0;
        controller.send(text);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
