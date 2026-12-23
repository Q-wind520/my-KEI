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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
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
    private static final int COLOR_ASSISTANT = 0xFFFFE4E2;
    private static final int COLOR_TOOL = 0xFFCCAEAF;
    private static final int COLOR_TEXT = 0xFFF8ECEE;
    private static final int COLOR_MUTED = 0xFFC9AEAF;
    private static final int COLOR_CARD = 0xFF2D1A20;
    private static final int COLOR_CARD_BG = 0xFF1B1318;
    private static final int COLOR_CARD_OUTLINE = 0xFF4A2E38;
    private static final int INFO_CYAN = 0xFF9ADCF0;
    private static final int INFO_GREEN = 0xFF9FE3B0;
    private static final int INFO_AMBER = 0xFFF5CE86;
    private static final int INFO_LAVENDER = 0xFFC9B6FF;
    private static final int INFO_BLUE = 0xFF8FB8FF;
    private static final int INFO_ORANGE = 0xFFFFB58F;
    private static final int INFO_PURPLE = 0xFFD7A6FF;
    private static final int INFO_RED = 0xFFFF8C8C;
    private static final int ROW_H = 22;
    private static final ResourceLocation HALO_ICON = new ResourceLocation("mykei", "textures/gui/kei_halo.png");
    private static final int HALO_SIZE = 20;
    private static final int HEADER_TITLE_X = 36;

    private static boolean statusExpanded = true;
    private static boolean playerExpanded = true;
    private static boolean systemExpanded = true;

    private record SessionRow(int x, int y, int w, int h, String id) {
    }

    private record ChatLine(FormattedCharSequence sequence, int color) {
    }

    private record SectionHit(int x, int y, int w, int h, int section) {
    }

    private record Span(String text, int color) {
    }

    private record CardLine(List<Span> spans, boolean spacerFlag, double progress, int progressColor) {
        static CardLine text(List<Span> spans) {
            return new CardLine(List.copyOf(spans), false, -1, 0);
        }

        static CardLine spacer() {
            return new CardLine(List.of(), true, -1, 0);
        }

        static CardLine bar(double progress, int color) {
            return new CardLine(List.of(), false, Math.max(0, Math.min(1, progress)), color);
        }
    }

    private KeiChatController controller;
    private EditBox input;
    private Button sendButton;
    private Button stopButton;
    private Button settingsButton;
    private Button newButton;
    private Button deleteButton;
    private Button allowOnceButton;
    private Button allowSessionButton;
    private Button denyButton;

    private final List<SessionRow> sessionRows = new ArrayList<>();
    private final List<SectionHit> sectionHits = new ArrayList<>();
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
                KeiAppearance.translatable("kei.input.placeholder"));
        this.input.setHint(KeiAppearance.translatable("kei.input.hint"));
        this.input.setMaxLength(2000);
        this.input.setFormatter((value, cursor) -> FormattedCharSequence.forward(value == null ? "" : value,
                KeiAppearance.style()));
        this.addRenderableWidget(this.input);
        this.setInitialFocus(this.input);

        this.sendButton = this.addRenderableWidget(Button.builder(KeiAppearance.translatable("kei.button.send"), b -> submit())
                .bounds(chatX + chatW - 90, inputY, 44, 20).build());
        this.stopButton = this.addRenderableWidget(Button.builder(KeiAppearance.translatable("kei.button.stop"), b -> KeiService.stopActive())
                .bounds(chatX + chatW - 44, inputY, 44, 20).build());

        this.settingsButton = this.addRenderableWidget(Button.builder(
                KeiAppearance.translatable("kei.button.settings"), b -> openSettings())
                .bounds(8, this.height - 82, sidebarW - 16, 20).build());
        this.newButton = this.addRenderableWidget(Button.builder(
                KeiAppearance.translatable("kei.button.new_chat"), b -> {
            controller.newSession();
            scrollOffset = 0;
        }).bounds(8, this.height - 58, sidebarW - 16, 20).build());
        this.deleteButton = this.addRenderableWidget(Button.builder(
                KeiAppearance.translatable("kei.button.delete_chat"), b -> {
            controller.deleteCurrentSession();
            scrollOffset = 0;
        }).bounds(8, this.height - 34, sidebarW - 16, 20).build());

        int cardY = inputY - 80;
        int gap = 6;
        int total = Math.max(120, chatW - 20);
        int buttonW = Math.max(36, (total - gap * 2) / 3);
        int buttonX = chatX + 10;
        int buttonY = cardY + 46;
        Component onceLabel = KeiAppearance.translatable(buttonW < 72 ? "kei.button.once" : "kei.button.allow_once");
        Component sessionLabel = KeiAppearance.translatable(buttonW < 72 ? "kei.button.session" : "kei.button.allow_session");
        this.allowOnceButton = this.addRenderableWidget(Button.builder(onceLabel, b ->
                controller.resolveConfirmation(ConfirmationResult.ALLOW_ONCE))
                .bounds(buttonX, buttonY, buttonW, 18).build());
        this.allowSessionButton = this.addRenderableWidget(Button.builder(sessionLabel, b ->
                controller.resolveConfirmation(ConfirmationResult.ALLOW_SESSION))
                .bounds(buttonX + buttonW + gap, buttonY, buttonW, 18).build());
        this.denyButton = this.addRenderableWidget(Button.builder(KeiAppearance.translatable("kei.button.deny"), b ->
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
        KeiChatController.ConfirmationPrompt confirmation = controller.pendingConfirmation();
        boolean pending = confirmation != null;
        allowOnceButton.visible = pending;
        allowSessionButton.visible = pending && confirmation.allowSession();
        allowSessionButton.active = pending && confirmation.allowSession();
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
        graphics.fill(0, 29, this.width, 30, accent());

        graphics.blit(HALO_ICON, 10, 5, 0, 0, HALO_SIZE, HALO_SIZE, HALO_SIZE, HALO_SIZE);
        drawText(graphics, "KEI OS", HEADER_TITLE_X, 11, accent(), true);
        String status = "● " + localizedStatus();
        int statusColor = controller != null && controller.isRunning() ? accent() : COLOR_MUTED;
        int statusX = this.width - textWidth(status) - 10;
        drawText(graphics, status, statusX, 11, statusColor, true);
        String permission = safePermission();
        String meta = I18n.get("kei.header.meta", "● " + permissionLabel(permission), safeModel());
        int metaColor = switch (permission == null ? "" : permission.toLowerCase(Locale.ROOT)) {
            case "operator" -> INFO_RED;
            case "play" -> INFO_GREEN;
            default -> INFO_CYAN;
        };
        drawText(graphics, meta, Math.max(80, statusX - textWidth(meta) - 14), 11, metaColor, true);

        renderSidebar(graphics);
        renderChat(graphics);
        graphics.flush();
        renderRightSidebar(graphics);
        graphics.flush();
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
        drawText(graphics, I18n.get("kei.sidebar.sessions"), 10, 38, accent(), true);
        sessionRows.clear();
        if (controller == null) {
            return;
        }
        List<ChatSession> sessions = controller.sessions();
        ChatSession current = controller.currentSession();
        int rowY = 52;
        int maxRows = Math.max(0, (this.height - rowY - 92) / ROW_H);
        for (int i = 0; i < sessions.size() && i < maxRows; i++) {
            ChatSession session = sessions.get(i);
            boolean selected = current != null && current.id().equals(session.id());
            int y = rowY + i * ROW_H;
            if (selected) {
                graphics.fill(6, y, this.sidebarW - 6, y + ROW_H - 2, KeiAppearance.selectedBg());
                graphics.fill(6, y, 8, y + ROW_H - 2, accent());
            }
            String title = session.title() == null ? I18n.get("kei.chat.new_title") : session.title();
            if (ChatSession.DEFAULT_TITLE.equals(title)) {
                title = I18n.get("kei.chat.new_title");
            }
            while (textWidth(title) > this.sidebarW - 24 && title.length() > 1) {
                title = title.substring(0, title.length() - 1);
            }
            drawText(graphics, title, 12, y + 6, selected ? 0xFFFFFFFF : COLOR_MUTED, false);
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
            boolean tool;
            if (SessionMessage.ROLE_USER.equals(message.role())) {
                prefix = I18n.get("kei.chat.prefix.user");
                color = KeiAppearance.softAccent();
                tool = false;
            } else if (SessionMessage.ROLE_ASSISTANT.equals(message.role())) {
                prefix = I18n.get("kei.chat.prefix.assistant");
                color = COLOR_ASSISTANT;
                tool = false;
            } else {
                prefix = I18n.get("kei.chat.prefix.tool");
                color = COLOR_TOOL;
                tool = true;
            }
            String content = message.content() == null ? "" : message.content();
            int wrapWidth = Math.max(60, chatW - 20);
            if (tool) {
                String text = prefix + content;
                for (FormattedCharSequence sequence : KeiAppearance.split(this.font, text, wrapWidth)) {
                    lines.add(new ChatLine(sequence, color));
                }
            } else {
                List<MarkdownRenderer.Line> mdLines = MarkdownRenderer.parse(content);
                if (mdLines.isEmpty()) {
                    mdLines = List.of(MarkdownRenderer.Line.blankLine());
                }
                boolean firstLine = true;
                for (MarkdownRenderer.Line mdLine : mdLines) {
                    if (mdLine.blank()) {
                        lines.add(new ChatLine(null, color));
                        continue;
                    }
                    MutableComponent rendered = Component.empty();
                    if (firstLine) {
                        rendered.append(Component.literal(prefix).withStyle(KeiAppearance.style()));
                        firstLine = false;
                    }
                    for (MarkdownRenderer.StyleSpan span : mdLine.spans()) {
                        Style style = KeiAppearance.style();
                        if (span.bold()) {
                            style = style.withBold(true);
                        }
                        if (span.italic()) {
                            style = style.withItalic(true);
                        }
                        if (span.underline()) {
                            style = style.withUnderlined(true);
                        }
                        if (span.strike()) {
                            style = style.withStrikethrough(true);
                        }
                        if (span.code()) {
                            style = style.withColor(TextColor.fromRgb(MarkdownRenderer.COLOR_CODE));
                        } else if (span.color() != -1) {
                            style = style.withColor(TextColor.fromRgb(span.color()));
                        }
                        rendered.append(Component.literal(span.text()).withStyle(style));
                    }
                    for (FormattedCharSequence sequence : KeiAppearance.split(this.font, rendered, wrapWidth)) {
                        lines.add(new ChatLine(sequence, color));
                    }
                }
            }
            lines.add(new ChatLine(null, color));
        }
        if (controller.isRunning()) {
            String status = I18n.get("kei.chat.activity", localizedStatus());
            for (FormattedCharSequence sequence : KeiAppearance.split(this.font, status, Math.max(60, chatW - 20))) {
                lines.add(new ChatLine(sequence, accent()));
            }
        }
        if (lines.isEmpty()) {
            String hint = I18n.get("kei.chat.empty_hint");
            for (FormattedCharSequence sequence : KeiAppearance.split(this.font, hint, Math.max(60, chatW - 20))) {
                lines.add(new ChatLine(sequence, COLOR_MUTED));
            }
        }
        int clipBottom = chatBottom;
        KeiChatController.ConfirmationPrompt pending = controller.pendingConfirmation();
        if (pending != null) {
            int cardTop = confirmationCardLayout(pending).cardY();
            clipBottom = Math.min(chatBottom, Math.max(chatY + lineHeight(), cardTop - 4));
        }
        int visible = Math.max(1, (clipBottom - chatY) / lineHeight());
        int max = Math.max(0, lines.size() - visible);
        maxScroll = max;
        scrollOffset = Math.max(0, Math.min(scrollOffset, max));
        int start = Math.max(0, lines.size() - visible - scrollOffset);
        int end = Math.min(lines.size(), start + visible);
        graphics.enableScissor(chatX, chatY, chatX + chatW, clipBottom);
        int y = chatY + 2;
        for (int i = start; i < end; i++) {
            ChatLine line = lines.get(i);
            if (line.sequence() != null) {
                KeiAppearance.drawSequence(graphics, this.font, line.sequence(), chatX + 4, y, line.color());
            }
            y += lineHeight();
        }
        graphics.disableScissor();
        if (maxScroll > 0) {
            int trackTop = chatY + 4;
            int trackH = Math.max(20, clipBottom - trackTop - 4);
            int barH = Math.max(12, trackH * visible / Math.max(1, lines.size()));
            int barY = trackTop + (int) ((long) (trackH - barH) * (maxScroll - scrollOffset) / Math.max(1, maxScroll));
            graphics.fill(chatX + chatW - 4, barY, chatX + chatW - 1, barY + barH, accent());
        }
    }

    private void renderRightSidebar(GuiGraphics graphics) {
        int rightStart = this.width - rightSidebarW;
        if (rightStart <= 0) {
            return;
        }
        KeiSidebarCollector.Snapshot snapshot = sidebarCollector.sample();
        KeiMetricsTracker.TurnStats stats = controller == null ? null : controller.metrics();
        sectionHits.clear();
        graphics.enableScissor(rightStart, 31, this.width, this.height - 4);
        int cardX = rightStart + 4;
        int cardW = Math.max(60, rightSidebarW - 8);
        int textW = Math.max(32, cardW - 14);
        int y = 36;
        y = renderCard(graphics, 0, cardX, y, cardW, I18n.get("kei.sidebar.status"), accent(),
                statusExpanded, buildStatusLines(stats, textW));
        y += 6;
        y = renderCard(graphics, 1, cardX, y, cardW, I18n.get("kei.sidebar.player"), INFO_GREEN,
                playerExpanded, buildPlayerLines(snapshot.player(), textW));
        y += 6;
        y = renderCard(graphics, 2, cardX, y, cardW, I18n.get("kei.sidebar.system"), INFO_BLUE,
                systemExpanded, buildSystemLines(snapshot.system(), textW));
        graphics.disableScissor();
    }

    private int renderCard(GuiGraphics graphics, int section, int x, int y, int w, String title, int accent,
                           boolean expanded, List<CardLine> lines) {
        int headerH = Math.max(16, lineHeight() + 5);
        int contentHeight = 0;
        if (expanded) {
            for (CardLine line : lines) {
                contentHeight += line.spacerFlag() ? 3 : (line.progress() >= 0 ? 8 : lineHeight());
            }
        }
        int height = headerH + (expanded ? contentHeight + 6 : 0);
        graphics.fill(x, y, x + w, y + height, COLOR_CARD_BG);
        drawOutline(graphics, x, y, w, height, COLOR_CARD_OUTLINE);
        graphics.fill(x, y, x + 3, y + height, accent);
        String arrow = expanded ? "▾" : "▸";
        drawText(graphics, arrow + " " + title, x + 8, y + 4, accent, true);
        if (expanded) {
            int yy = y + headerH;
            for (CardLine line : lines) {
                if (line.spacerFlag()) {
                    yy += 3;
                    continue;
                }
                if (line.progress() >= 0) {
                    int barX = x + 7;
                    int barW = Math.max(10, w - 14);
                    int barY = yy + 1;
                    graphics.fill(barX, barY, barX + barW, barY + 4, 0xFF2D2228);
                    int filled = (int) Math.round(barW * line.progress());
                    if (filled > 0) {
                        graphics.fill(barX, barY, barX + filled, barY + 4, line.progressColor());
                    }
                    yy += 8;
                    continue;
                }
                int tx = x + 7;
                for (Span span : line.spans()) {
                    drawText(graphics, span.text(), tx, yy, span.color(), false);
                    tx += textWidth(span.text());
                }
                yy += lineHeight();
            }
        }
        sectionHits.add(new SectionHit(x, y, w, headerH, section));
        return y + height;
    }

    private static void drawOutline(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y, x + 1, y + h, color);
        graphics.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static Span span(String text, int color) {
        return new Span(text == null ? "" : text, color);
    }

    private static void addParagraph(List<CardLine> lines, List<Span> spans, int width, KeiScreen screen) {
        if (!lines.isEmpty()) {
            lines.add(CardLine.spacer());
        }
        lines.addAll(screen.wrapSpans(spans, width));
    }

    private List<CardLine> wrapSpans(List<Span> spans, int maxWidth) {
        List<CardLine> result = new ArrayList<>();
        List<Span> current = new ArrayList<>();
        int currentWidth = 0;
        for (Span span : spans) {
            String text = span.text();
            StringBuilder chunk = new StringBuilder();
            for (int i = 0; i < text.length(); ) {
                int cp = text.codePointAt(i);
                String ch = new String(Character.toChars(cp));
                i += Character.charCount(cp);
                int w = textWidth(ch);
                if (currentWidth + w > maxWidth && currentWidth > 0) {
                    if (chunk.length() > 0) {
                        current.add(span(chunk.toString(), span.color()));
                        chunk.setLength(0);
                    }
                    result.add(CardLine.text(current));
                    current = new ArrayList<>();
                    currentWidth = 0;
                }
                chunk.append(ch);
                currentWidth += w;
            }
            if (chunk.length() > 0) {
                current.add(span(chunk.toString(), span.color()));
            }
        }
        if (!current.isEmpty() || result.isEmpty()) {
            result.add(CardLine.text(current));
        }
        return result;
    }

    private List<CardLine> buildStatusLines(KeiMetricsTracker.TurnStats stats, int width) {
        List<CardLine> lines = new ArrayList<>();
        if (stats == null) {
            return lines;
        }
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.context.label"), accent()),
                span(I18n.get("kei.sidebar.context.value", stats.estimatedContextTokens(),
                        stats.historyMessages(), stats.contextChars()), INFO_CYAN)), width, this);
        int denom = stats.cacheHitTokens() + stats.cacheMissTokens();
        if (denom > 0) {
            double rate = stats.cacheHitRate();
            int color = rate >= 0.5 ? INFO_GREEN : rate > 0 ? INFO_AMBER : INFO_RED;
            String pct = String.format(Locale.ROOT, "%.1f", rate * 100.0);
            addParagraph(lines, List.of(
                    span(I18n.get("kei.sidebar.kv.label"), accent()),
                    span(I18n.get("kei.sidebar.kv.value", pct, stats.cacheHitTokens(), denom), color)), width, this);
            lines.add(CardLine.bar(rate, color));
        } else {
            addParagraph(lines, List.of(
                    span(I18n.get("kei.sidebar.kv.label"), accent()),
                    span(I18n.get("kei.sidebar.kv.empty"), COLOR_MUTED)), width, this);
        }
        String rate = String.format(Locale.ROOT, "%.1f", stats.avgTokensPerSecond());
        String duration = String.format(Locale.ROOT, "%.1f", stats.avgDurationMs() / 1000.0);
        String ttft = String.format(Locale.ROOT, "%.0f", stats.avgTtftMs());
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.turns.label"), accent()),
                span(I18n.get("kei.sidebar.turns.speed", rate), INFO_CYAN),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.turns.duration", duration), INFO_LAVENDER),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.turns.ttft", ttft), INFO_AMBER),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.turns.count", stats.measuredTurns()), accent())), width, this);
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.sources.label"), accent()),
                span(I18n.get("kei.sidebar.sources.chat", stats.historyMessages()), INFO_BLUE),
                span(" (", COLOR_MUTED),
                span(I18n.get("kei.sidebar.sources.user", stats.userMessages()), INFO_CYAN),
                span(" / ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.sources.assistant", stats.assistantMessages()), accent()),
                span(") · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.sources.tools", stats.toolMessages()), INFO_AMBER),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.sources.system"), COLOR_MUTED)), width, this);
        return lines;
    }

    private List<CardLine> buildPlayerLines(KeiSidebarCollector.PlayerStatus player, int width) {
        List<CardLine> lines = new ArrayList<>();
        if (!player.inWorld()) {
            addParagraph(lines, List.of(span(I18n.get("kei.sidebar.not_in_world"), COLOR_MUTED)), width, this);
            return lines;
        }
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.name_label"), accent()),
                span(player.name(), INFO_GREEN)), width, this);
        double ratio = player.maxHealth() > 0 ? player.health() / player.maxHealth() : 0;
        int healthColor = ratio >= 0.6 ? INFO_GREEN : ratio >= 0.3 ? INFO_AMBER : INFO_RED;
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.health_label"), accent()),
                span(formatNumber(player.health()) + "/" + formatNumber(player.maxHealth()), healthColor),
                span(I18n.get("kei.sidebar.player.absorption", formatNumber(player.absorption())), INFO_CYAN),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.player.armor_label"), accent()),
                span(Integer.toString(player.armor()), INFO_BLUE),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.player.food_label"), accent()),
                span(player.food() + "/20", INFO_ORANGE)), width, this);
        String selected = player.selectedItem() == null || player.selectedItem().isBlank()
                ? I18n.get("kei.sidebar.empty") : player.selectedItem();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.inventory_label"), accent()),
                span(I18n.get("kei.sidebar.player.slots_value", player.usedSlots(), player.totalSlots()), INFO_CYAN),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.player.items_value", player.totalItems()), INFO_GREEN),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.player.held_label"), accent()),
                span(selected, INFO_AMBER)), width, this);
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.position_label"), accent()),
                span(coordinate(player.x()) + ", " + coordinate(player.y()) + ", " + coordinate(player.z()), INFO_CYAN),
                span(" · ", COLOR_MUTED),
                span(player.dimension(), INFO_LAVENDER)), width, this);
        String facingKey = "kei.direction." + player.facing();
        String facing = I18n.exists(facingKey) ? I18n.get(facingKey) : player.facing();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.view_label"), accent()),
                span(facing, INFO_AMBER),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.player.angles", coordinate(player.yaw()), coordinate(player.pitch())),
                        COLOR_MUTED)), width, this);
        return lines;
    }

    private List<CardLine> buildSystemLines(KeiSidebarCollector.SystemStatus system, int width) {
        List<CardLine> lines = new ArrayList<>();
        String na = I18n.get("kei.sidebar.not_available");
        int fpsColor = system.fps() >= 60 ? INFO_GREEN : system.fps() >= 30 ? INFO_AMBER : INFO_RED;
        String tpsText = system.tps() < 0 ? na : String.format(Locale.ROOT, "%.1f", system.tps());
        int tpsColor = system.tps() < 0 ? COLOR_MUTED
                : system.tps() >= 19.5 ? INFO_GREEN : system.tps() >= 15 ? INFO_AMBER : INFO_RED;
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.system.fps_label"), accent()),
                span(Integer.toString(system.fps()), fpsColor),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.system.tps_label"), accent()),
                span(tpsText, tpsColor),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.system.online_label"), accent()),
                span(Integer.toString(system.onlinePlayers()), INFO_CYAN)), width, this);
        String loadText = system.cpuLoadPercent() < 0
                ? na : String.format(Locale.ROOT, "%.0f%%", system.cpuLoadPercent());
        int loadColor = system.cpuLoadPercent() < 0 ? COLOR_MUTED
                : system.cpuLoadPercent() < 60 ? INFO_GREEN : system.cpuLoadPercent() < 85 ? INFO_AMBER : INFO_RED;
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.system.cpu_label"), accent()),
                span(system.cpuName(), INFO_CYAN),
                span(I18n.get("kei.sidebar.system.cores_value", system.cpuCores()), COLOR_MUTED),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.system.load_label"), accent()),
                span(loadText, loadColor)), width, this);
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.system.gpu_label"), accent()),
                span(system.gpuName(), INFO_LAVENDER)), width, this);
        double ramRatio = system.systemRamTotal() > 0
                ? system.systemRamUsed() / (double) system.systemRamTotal() : -1;
        String ramPct = ramRatio < 0 ? na : String.format(Locale.ROOT, "%.0f", ramRatio * 100.0);
        int ramColor = ramRatio < 0 ? COLOR_MUTED
                : ramRatio < 0.7 ? INFO_GREEN : ramRatio < 0.9 ? INFO_AMBER : INFO_RED;
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.system.memory_label"), accent()),
                span(I18n.get("kei.sidebar.system.system_ram_label"), COLOR_MUTED),
                span(KeiSidebarCollector.formatBytes(system.systemRamUsed()) + "/"
                        + KeiSidebarCollector.formatBytes(system.systemRamTotal())
                        + " (" + ramPct + "%)", ramColor),
                span(" · ", COLOR_MUTED),
                span(I18n.get("kei.sidebar.system.java_ram_label"), COLOR_MUTED),
                span(KeiSidebarCollector.formatBytes(system.javaUsed()) + "/"
                        + KeiSidebarCollector.formatBytes(system.javaMax()), INFO_PURPLE)), width, this);
        return lines;
    }

    private static int accent() {
        return KeiAppearance.accent();
    }

    private static int brightAccent() {
        return KeiAppearance.brightAccent();
    }

    private int textWidth(String text) {
        return KeiAppearance.textWidth(this.font, text);
    }

    private int lineHeight() {
        return KeiAppearance.lineHeight();
    }

    private void drawText(GuiGraphics graphics, String text, int x, int y, int color, boolean shadow) {
        KeiAppearance.draw(graphics, this.font, text, x, y, color, shadow);
    }

    private void openSettings() {
        this.minecraft.setScreen(new KeiSettingsScreen(this));
    }

    private void toggleSection(int section) {
        if (section == 0) {
            statusExpanded = !statusExpanded;
        } else if (section == 1) {
            playerExpanded = !playerExpanded;
        } else if (section == 2) {
            systemExpanded = !systemExpanded;
        }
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

    private record ConfirmationCard(int cardY, int cardH, List<String> lines, int lineHeight,
                                    boolean operatorAction, int maxSummaryWidth) {
    }

    private ConfirmationCard confirmationCardLayout(KeiChatController.ConfirmationPrompt pending) {
        int bottom = this.height - 30 - 8;
        boolean operatorAction = !pending.allowSession();
        int maxSummaryWidth = Math.max(40, chatW - 24);
        String summary = pending.summary() == null ? "" : pending.summary();
        int lh = lineHeight();
        int warningReserve = operatorAction ? lh + 4 : 4;
        int maxLines = Math.max(1, (bottom - 44 - 30 - warningReserve - 26) / Math.max(1, lh));
        List<String> lines = new ArrayList<>();
        if (summary.isEmpty()) {
            lines.add("");
        } else {
            lines.addAll(KeiAppearance.wrapPlain(this.font, summary, maxSummaryWidth));
        }
        if (lines.isEmpty()) {
            lines.add("");
        }
        int shown = Math.min(lines.size(), maxLines);
        if (lines.size() > shown) {
            String last = lines.get(shown - 1);
            lines = new ArrayList<>(lines.subList(0, shown));
            lines.set(shown - 1, last + "...");
        }
        int extra = Math.max(0, (lines.size() - 1) * lh);
        int cardH = 72 + extra;
        int cardY = bottom - cardH;
        return new ConfirmationCard(cardY, cardH, lines, lh, operatorAction, maxSummaryWidth);
    }

    private void renderConfirmation(GuiGraphics graphics) {
        if (controller == null) {
            return;
        }
        KeiChatController.ConfirmationPrompt pending = controller.pendingConfirmation();
        if (pending == null) {
            return;
        }
        ConfirmationCard layout = confirmationCardLayout(pending);
        int cardY = layout.cardY();
        int cardH = layout.cardH();
        boolean operatorAction = layout.operatorAction();
        int maxSummaryWidth = layout.maxSummaryWidth();
        List<String> lines = layout.lines();
        int lh = layout.lineHeight();
        graphics.flush();
        graphics.fill(chatX, cardY, chatX + chatW, cardY + cardH, COLOR_CARD);
        graphics.fill(chatX, cardY, chatX + chatW, cardY + 1, operatorAction ? 0xFFFF8C8C : accent());
        graphics.fill(chatX, cardY + cardH - 1, chatX + chatW, cardY + cardH, operatorAction ? 0xFFFF8C8C : accent());
        graphics.fill(chatX, cardY, chatX + 1, cardY + cardH, operatorAction ? 0xFFFF8C8C : accent());
        graphics.fill(chatX + chatW - 1, cardY, chatX + chatW, cardY + cardH, operatorAction ? 0xFFFF8C8C : accent());
        String title = I18n.get("kei.confirm.title", pending.toolName());
        drawText(graphics, title, chatX + 10, cardY + 8, operatorAction ? 0xFFFF8C8C : brightAccent(), true);
        int y = cardY + 20;
        for (String line : lines) {
            drawText(graphics, line, chatX + 10, y, COLOR_TEXT, true);
            y += lh;
        }
        if (operatorAction) {
            String warning = I18n.get("kei.confirm.operator_warning");
            if (textWidth(warning) > maxSummaryWidth) {
                while (warning.length() > 1 && textWidth(warning + "...") > maxSummaryWidth) {
                    warning = warning.substring(0, warning.length() - 1);
                }
                warning = warning + "...";
            }
            drawText(graphics, warning, chatX + 10, cardY + cardH - 40, 0xFFFF8C8C, true);
        }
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
        if (button == 0) {
            for (SectionHit hit : sectionHits) {
                if (mouseX >= hit.x() && mouseX <= hit.x() + hit.w()
                        && mouseY >= hit.y() && mouseY <= hit.y() + hit.h()) {
                    toggleSection(hit.section());
                    return true;
                }
            }
        }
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
    public void onClose() {
        boolean pending = controller != null && controller.pendingConfirmation() != null;
        top.qwind.mykei.action.ActionController actions = KeiService.actionController();
        if (pending || (actions != null && actions.isActive())) {
            KeiService.stopActive();
            if (pending) {
                controller.resolveConfirmation(ConfirmationResult.DENY);
            } else if (actions != null) {
                actions.cancel();
            }
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
