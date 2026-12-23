package top.qwind.mykei.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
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
    private static final int ROW_H = 22;
    private static final ResourceLocation HALO_ICON = new ResourceLocation("mykei", "textures/gui/kei_halo.png");
    private static final int HALO_SIZE = 20;
    private static final int HEADER_TITLE_X = 36;
    private static final int RIGHT_RAIL_W = 24;
    private static final int RAIL_BUTTON_W = 18;
    private static final int RAIL_BUTTON_H = 18;
    private static final int RAIL_BUTTON_GAP = 4;
    private static final int RAIL_START_Y = 36;

    private static boolean sidebarCollapsed;
    private static boolean statusExpanded = true;
    private static boolean playerExpanded = true;
    private static boolean systemExpanded = true;

    private record SessionRow(int x, int y, int w, int h, String id) {
    }

    private record TableCellText(FormattedCharSequence sequence, int xOffset) {
    }

    private record TableVisualLine(int width, boolean header, boolean rowTop, boolean rowBottom,
                                   List<TableCellText> cells) {
    }

    private record ChatLine(FormattedCharSequence sequence, int color, TableVisualLine table) {
        ChatLine(FormattedCharSequence sequence, int color) {
            this(sequence, color, null);
        }

        ChatLine(TableVisualLine table) {
            this(null, 0, table);
        }
    }

    private record SectionHit(int x, int y, int w, int h, int section) {
    }

    private record RailHit(int x, int y, int w, int h, int action) {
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
    private KeiTextField input;
    private KeiButton sendButton;
    private KeiButton stopButton;
    private KeiButton settingsButton;
    private KeiButton newButton;
    private KeiButton deleteButton;
    private KeiButton allowOnceButton;
    private KeiButton allowSessionButton;
    private KeiButton allowAllButton;
    private KeiButton denyButton;

    private final List<SessionRow> sessionRows = new ArrayList<>();
    private final List<SectionHit> sectionHits = new ArrayList<>();
    private final List<RailHit> railHits = new ArrayList<>();
    private final KeiSidebarCollector sidebarCollector = new KeiSidebarCollector();
    private List<ChatLine> cachedMessageLines = List.of();
    private long cachedChatSignature;
    private boolean chatCacheValid;
    private int headerAllowAllX = -1;
    private int headerAllowAllY;
    private int headerAllowAllW;
    private int headerAllowAllH;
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
        chatCacheValid = false;
        railHits.clear();
        sectionHits.clear();
        sessionRows.clear();
        headerAllowAllX = -1;
        headerAllowAllW = 0;
        recalculateLayout();
        int inputY = this.height - 30;

        int actionW = Math.min(44, Math.max(28, (chatW - 18) / 3));
        int sendX = chatX + chatW - actionW * 2 - 2;
        int stopX = chatX + chatW - actionW;
        int inputW = Math.max(20, sendX - 2 - (chatX + 6));
        this.input = new KeiTextField(this.font, chatX + 6, inputY, inputW, 20,
                KeiAppearance.translatable("kei.input.placeholder"));
        this.input.setHint(KeiAppearance.translatable("kei.input.hint"));
        this.input.setMaxLength(2000);
        this.input.setFormatter((value, cursor) -> FormattedCharSequence.forward(value == null ? "" : value,
                KeiAppearance.style()));
        this.addRenderableWidget(this.input);
        this.setInitialFocus(this.input);

        this.sendButton = this.addRenderableWidget(new KeiButton(sendX, inputY, actionW, 20,
                KeiAppearance.translatable("kei.button.send"), b -> submit(), KeiButton.Variant.PRIMARY));
        this.stopButton = this.addRenderableWidget(new KeiButton(stopX, inputY, actionW, 20,
                KeiAppearance.translatable("kei.button.stop"), b -> KeiService.stopActive(), KeiButton.Variant.SECONDARY));

        this.settingsButton = this.addRenderableWidget(new KeiButton(8, this.height - 82, sidebarW - 16, 20,
                KeiAppearance.translatable("kei.button.settings"), b -> openSettings(), KeiButton.Variant.SECONDARY));
        this.newButton = this.addRenderableWidget(new KeiButton(8, this.height - 58, sidebarW - 16, 20,
                KeiAppearance.translatable("kei.button.new_chat"), b -> {
            controller.newSession();
            scrollOffset = 0;
        }, KeiButton.Variant.SECONDARY));
        this.deleteButton = this.addRenderableWidget(new KeiButton(8, this.height - 34, sidebarW - 16, 20,
                KeiAppearance.translatable("kei.button.delete_chat"), b -> {
            controller.deleteCurrentSession();
            scrollOffset = 0;
        }, KeiButton.Variant.DANGER));

        int gap = 4;
        int total = Math.max(120, chatW - 20);
        int half = Math.max(24, (total - gap) / 2);
        int buttonX = chatX + 10;
        int row1 = ConfirmationCardLayout.buttonRow1Y(this.height);
        int row2 = ConfirmationCardLayout.buttonRow2Y(this.height);
        this.allowOnceButton = this.addRenderableWidget(new KeiButton(buttonX, row1, half, 20,
                confirmationLabel("kei.button.allow_once", "kei.button.once", half, KeiButton.Variant.PRIMARY),
                b -> controller.resolveConfirmation(ConfirmationResult.ALLOW_ONCE),
                KeiButton.Variant.PRIMARY));
        this.allowSessionButton = this.addRenderableWidget(new KeiButton(buttonX, row1, half, 20,
                confirmationLabel("kei.button.allow_session", "kei.button.session", half, KeiButton.Variant.SECONDARY),
                b -> controller.resolveConfirmation(ConfirmationResult.ALLOW_SESSION),
                KeiButton.Variant.SECONDARY));
        this.allowAllButton = this.addRenderableWidget(new KeiButton(buttonX, row2, half, 20,
                confirmationLabel("kei.button.allow_all", "kei.button.allow_all_short", half, KeiButton.Variant.SECONDARY),
                b -> controller.resolveConfirmation(ConfirmationResult.ALLOW_ALL),
                KeiButton.Variant.SECONDARY));
        this.denyButton = this.addRenderableWidget(new KeiButton(buttonX, row2, half, 20,
                KeiAppearance.translatable("kei.button.deny"),
                b -> controller.resolveConfirmation(ConfirmationResult.DENY),
                KeiButton.Variant.GHOST));
        layoutConfirmationButtons(true);
        layoutChatControls();
        allowOnceButton.visible = false;
        allowSessionButton.visible = false;
        allowAllButton.visible = false;
        denyButton.visible = false;
    }

    private int railX() {
        return this.width - RIGHT_RAIL_W;
    }

    private int rightPanelX() {
        return sidebarCollapsed ? railX() : railX() - rightSidebarW;
    }

    private void recalculateLayout() {
        this.sidebarW = Math.max(112, Math.min(150, this.width / 5));
        this.rightSidebarW = Math.max(136, Math.min(196, this.width * 30 / 100));
        int pad = 10;
        this.chatX = sidebarW + pad;
        this.chatY = 36;
        int rightStart = rightPanelX();
        this.chatW = Math.max(90, rightStart - pad - chatX);
        int inputY = this.height - 30;
        this.chatBottom = inputY - 8;
    }

    private void layoutChatControls() {
        int inputY = this.height - 30;
        int actionW = Math.min(44, Math.max(28, (chatW - 18) / 3));
        int sendX = chatX + chatW - actionW * 2 - 2;
        int stopX = chatX + chatW - actionW;
        int inputW = Math.max(20, sendX - 2 - (chatX + 6));
        if (input != null) {
            input.setX(chatX + 6);
            input.setY(inputY);
            input.setWidth(inputW);
            input.setHeight(20);
        }
        if (sendButton != null) {
            sendButton.setX(sendX);
            sendButton.setY(inputY);
            sendButton.setWidth(actionW);
            sendButton.setHeight(20);
        }
        if (stopButton != null) {
            stopButton.setX(stopX);
            stopButton.setY(inputY);
            stopButton.setWidth(actionW);
            stopButton.setHeight(20);
        }
        if (allowOnceButton != null) {
            boolean allowSession = true;
            if (controller != null) {
                KeiChatController.ConfirmationPrompt pending = controller.pendingConfirmation();
                if (pending != null) {
                    allowSession = pending.allowSession();
                }
            }
            layoutConfirmationButtons(allowSession);
        }
    }

    private void toggleSidebarCollapsed() {
        sidebarCollapsed = !sidebarCollapsed;
        railHits.clear();
        sectionHits.clear();
        recalculateLayout();
        layoutChatControls();
    }

    private void setSectionExpanded(int section, boolean expanded) {
        if (section == 1) {
            statusExpanded = expanded;
        } else if (section == 2) {
            playerExpanded = expanded;
        } else if (section == 3) {
            systemExpanded = expanded;
        }
    }

    private Component confirmationLabel(String fullKey, String shortKey, int width, KeiButton.Variant variant) {
        String full = I18n.get(fullKey);
        String shortText = I18n.get(shortKey);
        int budget = KeiButton.textWidthBudget(width, ConfirmationCardLayout.BUTTON_H, variant);
        String chosen = KeiLabelFit.choose(full, shortText,
                KeiAppearance.textWidth(this.font, full), KeiAppearance.textWidth(this.font, shortText), budget);
        return KeiAppearance.literal(chosen);
    }

    private void layoutConfirmationButtons(boolean allowSession) {
        int gap = 4;
        int total = Math.max(120, chatW - 20);
        int half = Math.max(24, (total - gap) / 2);
        int x = chatX + 10;
        int row1 = ConfirmationCardLayout.buttonRow1Y(this.height);
        int row2 = ConfirmationCardLayout.buttonRow2Y(this.height);
        if (allowOnceButton != null) {
            allowOnceButton.setMessage(confirmationLabel("kei.button.allow_once", "kei.button.once",
                    half, KeiButton.Variant.PRIMARY));
            allowSessionButton.setMessage(confirmationLabel("kei.button.allow_session", "kei.button.session",
                    half, KeiButton.Variant.SECONDARY));
            allowAllButton.setMessage(confirmationLabel("kei.button.allow_all", "kei.button.allow_all_short",
                    half, KeiButton.Variant.SECONDARY));
            denyButton.setMessage(KeiAppearance.translatable("kei.button.deny"));
        }
        if (allowSession) {
            placeConfirmationButton(allowOnceButton, x, row1, half);
            placeConfirmationButton(allowSessionButton, x + half + gap, row1, half);
            placeConfirmationButton(allowAllButton, x, row2, half);
            placeConfirmationButton(denyButton, x + half + gap, row2, half);
        } else {
            placeConfirmationButton(allowOnceButton, x, row1, half);
            placeConfirmationButton(allowAllButton, x + half + gap, row1, half);
            placeConfirmationButton(denyButton, x, row2, total);
        }
    }

    private static void placeConfirmationButton(KeiButton button, int x, int y, int width) {
        button.setX(x);
        button.setY(y);
        button.setWidth(width);
        button.setHeight(ConfirmationCardLayout.BUTTON_H);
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
        if (pending) {
            layoutConfirmationButtons(confirmation.allowSession());
        }
        allowOnceButton.visible = pending;
        allowOnceButton.active = pending;
        allowSessionButton.visible = pending && confirmation.allowSession();
        allowSessionButton.active = pending && confirmation.allowSession();
        allowAllButton.visible = pending;
        allowAllButton.active = pending;
        denyButton.visible = pending;
        denyButton.active = pending;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int rightStart = rightPanelX();
        graphics.fill(0, 0, this.width, this.height, KeiTheme.bg());
        graphics.fill(0, 30, sidebarW, this.height, KeiTheme.panel());
        graphics.fill(Math.max(0, rightStart), 30, this.width, this.height, KeiTheme.panel());
        graphics.fillGradient(0, 0, this.width, 30, KeiTheme.headerTop(), KeiTheme.headerBottom());
        graphics.fill(sidebarW, 30, sidebarW + 1, this.height, KeiTheme.border());
        if (rightStart > 0) {
            graphics.fill(rightStart - 1, 30, rightStart, this.height, KeiTheme.border());
        }
        if (!sidebarCollapsed) {
            int rx = railX();
            if (rx > 0) {
                graphics.fill(rx - 1, 30, rx, this.height, KeiTheme.border());
            }
        }
        graphics.fill(0, 29, this.width, 30, accent());

        graphics.blit(HALO_ICON, 10, 5, 0, 0, HALO_SIZE, HALO_SIZE, HALO_SIZE, HALO_SIZE);
        drawText(graphics, "KEI OS", HEADER_TITLE_X, 11, accent(), true);
        String status = "● " + localizedStatus();
        int statusColor = controller != null && controller.isRunning() ? accent() : KeiTheme.textMuted();
        String permission = safePermission();
        String meta = I18n.get("kei.header.meta", "● " + permissionLabel(permission), safeModel());
        int metaColor = switch (permission == null ? "" : permission.toLowerCase(Locale.ROOT)) {
            case "operator" -> KeiTheme.danger();
            case "play" -> KeiTheme.success();
            default -> KeiTheme.info();
        };
        boolean allowAllActive = controller != null && controller.isSessionAllowAll();
        String chip = allowAllActive ? I18n.get("kei.header.allow_all_active") : "";
        int chipW = allowAllActive ? textWidth(chip) + 10 : 0;
        int titleEnd = HEADER_TITLE_X + textWidth("KEI OS");
        KeiHeaderLayout.Layout header = KeiHeaderLayout.compute(this.width, titleEnd, chipW,
                textWidth(status), textWidth(meta));
        drawText(graphics, status, header.statusX(), 11, statusColor, true);
        String shownMeta = meta;
        if (header.metaBudget() <= 0) {
            shownMeta = "";
        } else if (textWidth(shownMeta) > header.metaBudget()) {
            shownMeta = truncateToWidth(shownMeta, header.metaBudget());
        }
        if (!shownMeta.isEmpty()) {
            drawText(graphics, shownMeta, header.metaRight() - textWidth(shownMeta), 11, metaColor, true);
        }
        headerAllowAllX = -1;
        headerAllowAllW = 0;
        if (allowAllActive) {
            int chipX = header.chipX();
            boolean hovered = mouseX >= chipX && mouseX <= chipX + chipW
                    && mouseY >= header.chipY() && mouseY <= header.chipY() + header.chipH();
            KeiButton.draw(graphics, this.font, chipX, header.chipY(), header.chipW(), header.chipH(),
                    KeiAppearance.literal(chip), KeiButton.Variant.OPTION, true, hovered, false, true, false);
            headerAllowAllX = chipX;
            headerAllowAllY = header.chipY();
            headerAllowAllW = header.chipW();
            headerAllowAllH = header.chipH();
        }

        renderSidebar(graphics, mouseX, mouseY);
        renderChat(graphics);
        graphics.flush();
        renderRightSidebar(graphics, mouseX, mouseY);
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

    private void renderSidebar(GuiGraphics graphics, int mouseX, int mouseY) {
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
            boolean hovered = !selected && mouseX >= 6 && mouseX <= this.sidebarW - 6
                    && mouseY >= y && mouseY <= y + ROW_H - 2;
            if (selected) {
                graphics.fill(6, y, this.sidebarW - 6, y + ROW_H - 2, KeiTheme.selectedBg());
                graphics.fill(6, y, 8, y + ROW_H - 2, accent());
            } else if (hovered) {
                graphics.fill(6, y, this.sidebarW - 6, y + ROW_H - 2, KeiTheme.surface());
            }
            String title = session.title() == null ? I18n.get("kei.chat.new_title") : session.title();
            if (ChatSession.DEFAULT_TITLE.equals(title)) {
                title = I18n.get("kei.chat.new_title");
            }
            while (textWidth(title) > this.sidebarW - 24 && title.length() > 1) {
                title = title.substring(0, title.length() - 1);
            }
            drawText(graphics, title, 12, y + 6, selected ? KeiTheme.text() : (hovered ? KeiTheme.text() : KeiTheme.textMuted()), false);
            sessionRows.add(new SessionRow(6, y, this.sidebarW - 12, ROW_H - 2, session.id()));
        }
    }

    private void renderChat(GuiGraphics graphics) {
        if (controller == null) {
            return;
        }
        List<ChatLine> lines = new ArrayList<>(messageLines(controller.messages()));
        if (controller.isRunning()) {
            String status = I18n.get("kei.chat.activity", localizedStatus());
            for (FormattedCharSequence sequence : KeiAppearance.split(this.font, status, Math.max(60, chatW - 20))) {
                lines.add(new ChatLine(sequence, accent()));
            }
        }
        if (lines.isEmpty()) {
            String hint = I18n.get("kei.chat.empty_hint");
            for (FormattedCharSequence sequence : KeiAppearance.split(this.font, hint, Math.max(60, chatW - 20))) {
                lines.add(new ChatLine(sequence, KeiTheme.textMuted()));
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
            if (line.table() != null) {
                drawTableLine(graphics, line.table(), chatX + 4, y);
            } else if (line.sequence() != null) {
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

    private List<ChatLine> messageLines(List<SessionMessage> messages) {
        long signature = chatSignature(messages);
        if (chatCacheValid && cachedChatSignature == signature) {
            return cachedMessageLines;
        }
        List<ChatLine> lines = new ArrayList<>();
        for (SessionMessage message : messages) {
            String prefix;
            int color;
            boolean tool;
            if (SessionMessage.ROLE_USER.equals(message.role())) {
                prefix = I18n.get("kei.chat.prefix.user");
                color = KeiTheme.accentSoft();
                tool = false;
            } else if (SessionMessage.ROLE_ASSISTANT.equals(message.role())) {
                prefix = I18n.get("kei.chat.prefix.assistant");
                color = KeiTheme.assistantText();
                tool = false;
            } else {
                prefix = I18n.get("kei.chat.prefix.tool");
                color = KeiTheme.toolText();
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
                List<MarkdownRenderer.Block> mdBlocks = MarkdownRenderer.parse(content);
                if (mdBlocks.isEmpty()) {
                    mdBlocks = List.of(MarkdownRenderer.Line.blankLine());
                }
                boolean firstLine = true;
                for (int blockIndex = 0; blockIndex < mdBlocks.size(); blockIndex++) {
                    MarkdownRenderer.Block block = mdBlocks.get(blockIndex);
                    if (block instanceof MarkdownRenderer.Table table) {
                        if (firstLine) {
                            for (FormattedCharSequence sequence : KeiAppearance.split(this.font, prefix, wrapWidth)) {
                                lines.add(new ChatLine(sequence, color));
                            }
                            firstLine = false;
                        }
                        appendTableLines(lines, table, wrapWidth);
                        if (blockIndex < mdBlocks.size() - 1
                                && !(mdBlocks.get(blockIndex + 1) instanceof MarkdownRenderer.Line nextLine
                                && nextLine.blank())) {
                            lines.add(new ChatLine(null, color));
                        }
                        continue;
                    }
                    MarkdownRenderer.Line mdLine = (MarkdownRenderer.Line) block;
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
        cachedMessageLines = List.copyOf(lines);
        cachedChatSignature = signature;
        chatCacheValid = true;
        return cachedMessageLines;
    }

    private long chatSignature(List<SessionMessage> messages) {
        long hash = 17;
        hash = hash * 31 + chatW;
        hash = hash * 31 + lineHeight();
        hash = hash * 31 + Math.round(KeiAppearance.scale() * 1000);
        hash = hash * 31 + accent();
        hash = hash * 31 + KeiAppearance.fontId().hashCode();
        hash = hash * 31 + I18n.get("kei.chat.prefix.user").hashCode();
        ChatSession current = controller == null ? null : controller.currentSession();
        hash = hash * 31 + (current == null || current.id() == null ? 0 : current.id().hashCode());
        hash = hash * 31 + messages.size();
        for (SessionMessage message : messages) {
            hash = hash * 31 + (message.role() == null ? 0 : message.role().hashCode());
            hash = hash * 31 + (message.content() == null ? 0 : message.content().hashCode());
        }
        return hash;
    }

    private void appendTableLines(List<ChatLine> lines, MarkdownRenderer.Table table, int wrapWidth) {
        int requestedColumns = table.headers().size();
        if (requestedColumns <= 0) {
            return;
        }
        int[] natural = new int[requestedColumns];
        for (int i = 0; i < requestedColumns; i++) {
            natural[i] = Math.max(natural[i], cellNaturalWidth(table.headers().get(i)));
        }
        for (List<List<MarkdownRenderer.StyleSpan>> row : table.rows()) {
            for (int i = 0; i < requestedColumns && i < row.size(); i++) {
                natural[i] = Math.max(natural[i], cellNaturalWidth(row.get(i)));
            }
        }
        int tableWidth = Math.max(60, wrapWidth);
        int[] contentWidths = MarkdownTableLayout.columnContentWidths(natural, tableWidth);
        int columns = contentWidths.length;
        if (columns <= 0) {
            return;
        }
        int padding = MarkdownTableLayout.paddingX(columns, tableWidth);
        int[] columnX = new int[columns];
        int cursor = MarkdownTableLayout.BORDER + padding;
        for (int i = 0; i < columns; i++) {
            columnX[i] = cursor;
            cursor += contentWidths[i] + padding * 2;
        }
        appendTableRow(lines, table.headers(), table.alignments(), contentWidths, columnX,
                tableWidth, true);
        for (List<List<MarkdownRenderer.StyleSpan>> row : table.rows()) {
            appendTableRow(lines, row, table.alignments(), contentWidths, columnX, tableWidth, false);
        }
    }

    private int cellNaturalWidth(List<MarkdownRenderer.StyleSpan> spans) {
        StringBuilder plain = new StringBuilder();
        if (spans != null) {
            for (MarkdownRenderer.StyleSpan span : spans) {
                plain.append(span.text());
            }
        }
        return Math.max(1, KeiAppearance.textWidth(this.font, plain.toString()));
    }

    private void appendTableRow(List<ChatLine> lines, List<List<MarkdownRenderer.StyleSpan>> cells,
                                List<MarkdownRenderer.Alignment> alignments, int[] contentWidths,
                                int[] columnX, int tableWidth, boolean header) {
        int columns = contentWidths.length;
        List<List<FormattedCharSequence>> cellLines = new ArrayList<>();
        int rowHeight = 1;
        for (int i = 0; i < columns; i++) {
            List<MarkdownRenderer.StyleSpan> spans = i < cells.size() ? cells.get(i) : List.of();
            MutableComponent component = buildCellComponent(spans, header);
            List<FormattedCharSequence> split = KeiAppearance.split(this.font, component,
                    Math.max(1, contentWidths[i]));
            cellLines.add(split);
            rowHeight = Math.max(rowHeight, split.size());
        }
        for (int visual = 0; visual < rowHeight; visual++) {
            List<TableCellText> lineCells = new ArrayList<>();
            for (int i = 0; i < columns; i++) {
                List<FormattedCharSequence> split = cellLines.get(i);
                if (visual >= split.size()) {
                    continue;
                }
                FormattedCharSequence sequence = split.get(visual);
                int sequenceWidth = (int) Math.round(this.font.width(sequence) * KeiAppearance.scale());
                MarkdownRenderer.Alignment alignment = i < alignments.size()
                        ? alignments.get(i) : MarkdownRenderer.Alignment.LEFT;
                int offset = 0;
                if (alignment == MarkdownRenderer.Alignment.CENTER) {
                    offset = Math.max(0, (contentWidths[i] - sequenceWidth) / 2);
                } else if (alignment == MarkdownRenderer.Alignment.RIGHT) {
                    offset = Math.max(0, contentWidths[i] - sequenceWidth);
                }
                lineCells.add(new TableCellText(sequence, columnX[i] + offset));
            }
            lines.add(new ChatLine(new TableVisualLine(tableWidth, header, visual == 0,
                    visual == rowHeight - 1, List.copyOf(lineCells))));
        }
    }

    private MutableComponent buildCellComponent(List<MarkdownRenderer.StyleSpan> spans, boolean header) {
        MutableComponent rendered = Component.empty();
        if (spans == null) {
            return rendered;
        }
        for (MarkdownRenderer.StyleSpan span : spans) {
            Style style = KeiAppearance.style();
            if (header || span.bold()) {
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
        return rendered;
    }

    private void drawTableLine(GuiGraphics graphics, TableVisualLine line, int x, int y) {
        int height = lineHeight();
        int width = line.width();
        int border = KeiTheme.border();
        graphics.fill(x, y, x + width, y + height, line.header() ? KeiTheme.surface() : KeiTheme.card());
        graphics.fill(x, y, x + 1, y + height, border);
        graphics.fill(x + width - 1, y, x + width, y + height, border);
        if (line.header() && line.rowTop()) {
            graphics.fill(x, y, x + width, y + 1, border);
        }
        if (line.rowBottom()) {
            graphics.fill(x, y + height - 1, x + width, y + height,
                    line.header() ? accent() : border);
        }
        int textY = y + Math.max(1, (height - 9) / 2);
        int textColor = line.header() ? brightAccent() : KeiTheme.text();
        for (TableCellText cell : line.cells()) {
            if (cell.sequence() != null) {
                KeiAppearance.drawSequence(graphics, this.font, cell.sequence(), x + cell.xOffset(), textY, textColor);
            }
        }
    }

    private void renderRightSidebar(GuiGraphics graphics, int mouseX, int mouseY) {
        sectionHits.clear();
        railHits.clear();
        if (sidebarCollapsed) {
            renderRail(graphics, mouseX, mouseY);
            return;
        }
        int contentStart = rightPanelX();
        if (contentStart <= 0) {
            renderRail(graphics, mouseX, mouseY);
            return;
        }
        KeiSidebarCollector.Snapshot snapshot = sidebarCollector.sample();
        KeiMetricsTracker.TurnStats stats = controller == null ? null : controller.metrics();
        int contentEnd = railX();
        graphics.enableScissor(contentStart, 31, contentEnd, this.height - 4);
        int cardX = contentStart + 4;
        int cardW = Math.max(60, rightSidebarW - 8);
        int textW = Math.max(32, cardW - 14);
        int y = 36;
        y = renderCard(graphics, 0, cardX, y, cardW, I18n.get("kei.sidebar.status"), accent(),
                statusExpanded, buildStatusLines(stats, textW), mouseX, mouseY);
        y += 6;
        y = renderCard(graphics, 1, cardX, y, cardW, I18n.get("kei.sidebar.player"), accent(),
                playerExpanded, buildPlayerLines(snapshot.player(), textW), mouseX, mouseY);
        y += 6;
        y = renderCard(graphics, 2, cardX, y, cardW, I18n.get("kei.sidebar.system"), accent(),
                systemExpanded, buildSystemLines(snapshot.system(), textW), mouseX, mouseY);
        graphics.disableScissor();
        renderRail(graphics, mouseX, mouseY);
    }

    private void renderRail(GuiGraphics graphics, int mouseX, int mouseY) {
        int rail = railX();
        int bx = rail + (RIGHT_RAIL_W - RAIL_BUTTON_W) / 2;
        int by = RAIL_START_Y;
        drawRailButton(graphics, mouseX, mouseY, bx, by, sidebarCollapsed ? "<" : ">",
                KeiButton.Variant.SECONDARY, false, 0);
        by += RAIL_BUTTON_H + RAIL_BUTTON_GAP;
        drawRailButton(graphics, mouseX, mouseY, bx, by, "1",
                KeiButton.Variant.OPTION, !sidebarCollapsed && statusExpanded, 1);
        by += RAIL_BUTTON_H + RAIL_BUTTON_GAP;
        drawRailButton(graphics, mouseX, mouseY, bx, by, "2",
                KeiButton.Variant.OPTION, !sidebarCollapsed && playerExpanded, 2);
        by += RAIL_BUTTON_H + RAIL_BUTTON_GAP;
        drawRailButton(graphics, mouseX, mouseY, bx, by, "3",
                KeiButton.Variant.OPTION, !sidebarCollapsed && systemExpanded, 3);
    }

    private void drawRailButton(GuiGraphics graphics, int mouseX, int mouseY, int x, int y, String label,
                                KeiButton.Variant variant, boolean selected, int action) {
        boolean hovered = mouseX >= x && mouseX <= x + RAIL_BUTTON_W
                && mouseY >= y && mouseY <= y + RAIL_BUTTON_H;
        KeiButton.draw(graphics, this.font, x, y, RAIL_BUTTON_W, RAIL_BUTTON_H,
                KeiAppearance.literal(label), variant, selected, hovered, false, true, false);
        railHits.add(new RailHit(x, y, RAIL_BUTTON_W, RAIL_BUTTON_H, action));
    }

    private int renderCard(GuiGraphics graphics, int section, int x, int y, int w, String title, int accent,
                           boolean expanded, List<CardLine> lines, int mouseX, int mouseY) {
        int headerH = Math.max(16, lineHeight() + 5);
        int contentHeight = 0;
        if (expanded) {
            for (CardLine line : lines) {
                contentHeight += line.spacerFlag() ? 3 : (line.progress() >= 0 ? 8 : lineHeight());
            }
        }
        int height = headerH + (expanded ? contentHeight + 6 : 0);
        boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + headerH;
        graphics.fill(x, y, x + w, y + height, KeiTheme.card());
        if (hovered) {
            graphics.fill(x + 1, y + 1, x + w - 1, y + headerH, KeiTheme.surface());
        }
        drawOutline(graphics, x, y, w, height, KeiTheme.border());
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
                    graphics.fill(barX, barY, barX + barW, barY + 4, KeiTheme.surfaceActive());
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
        int accent = accent();
        int text = KeiTheme.text();
        int muted = KeiTheme.textMuted();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.context.label"), muted),
                span(I18n.get("kei.sidebar.context.value", stats.estimatedContextTokens(),
                        stats.historyMessages(), stats.contextChars()), text)), width, this);
        int denom = stats.cacheHitTokens() + stats.cacheMissTokens();
        if (denom > 0) {
            double rate = stats.cacheHitRate();
            int color = rate >= 0.5 ? KeiTheme.success() : rate > 0 ? KeiTheme.warning() : KeiTheme.danger();
            String pct = String.format(Locale.ROOT, "%.1f", rate * 100.0);
            addParagraph(lines, List.of(
                    span(I18n.get("kei.sidebar.kv.label"), muted),
                    span(I18n.get("kei.sidebar.kv.value", pct, stats.cacheHitTokens(), denom), color)), width, this);
            lines.add(CardLine.bar(rate, color));
        } else {
            addParagraph(lines, List.of(
                    span(I18n.get("kei.sidebar.kv.label"), muted),
                    span(I18n.get("kei.sidebar.kv.empty"), muted)), width, this);
        }
        String rate = String.format(Locale.ROOT, "%.1f", stats.avgTokensPerSecond());
        String duration = String.format(Locale.ROOT, "%.1f", stats.avgDurationMs() / 1000.0);
        String ttft = String.format(Locale.ROOT, "%.0f", stats.avgTtftMs());
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.turns.label"), muted),
                span(I18n.get("kei.sidebar.turns.speed", rate), text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.turns.duration", duration), text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.turns.ttft", ttft), text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.turns.count", stats.measuredTurns()), accent)), width, this);
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.sources.label"), muted),
                span(I18n.get("kei.sidebar.sources.chat", stats.historyMessages()), text),
                span(" (", muted),
                span(I18n.get("kei.sidebar.sources.user", stats.userMessages()), text),
                span(" / ", muted),
                span(I18n.get("kei.sidebar.sources.assistant", stats.assistantMessages()), text),
                span(") · ", muted),
                span(I18n.get("kei.sidebar.sources.tools", stats.toolMessages()), text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.sources.system"), muted)), width, this);
        return lines;
    }

    private List<CardLine> buildPlayerLines(KeiSidebarCollector.PlayerStatus player, int width) {
        List<CardLine> lines = new ArrayList<>();
        int muted = KeiTheme.textMuted();
        int text = KeiTheme.text();
        if (!player.inWorld()) {
            addParagraph(lines, List.of(span(I18n.get("kei.sidebar.not_in_world"), muted)), width, this);
            return lines;
        }
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.name_label"), muted),
                span(player.name(), text)), width, this);
        double ratio = player.maxHealth() > 0 ? player.health() / player.maxHealth() : 0;
        int healthColor = ratio >= 0.6 ? KeiTheme.success() : ratio >= 0.3 ? KeiTheme.warning() : KeiTheme.danger();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.health_label"), muted),
                span(formatNumber(player.health()) + "/" + formatNumber(player.maxHealth()), healthColor),
                span(I18n.get("kei.sidebar.player.absorption", formatNumber(player.absorption())), text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.player.armor_label"), muted),
                span(Integer.toString(player.armor()), text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.player.food_label"), muted),
                span(player.food() + "/20", text)), width, this);
        String selected = player.selectedItem() == null || player.selectedItem().isBlank()
                ? I18n.get("kei.sidebar.empty") : player.selectedItem();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.inventory_label"), muted),
                span(I18n.get("kei.sidebar.player.slots_value", player.usedSlots(), player.totalSlots()), text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.player.items_value", player.totalItems()), text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.player.held_label"), muted),
                span(selected, text)), width, this);
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.position_label"), muted),
                span(coordinate(player.x()) + ", " + coordinate(player.y()) + ", " + coordinate(player.z()), text),
                span(" · ", muted),
                span(player.dimension(), text)), width, this);
        String facingKey = "kei.direction." + player.facing();
        String facing = I18n.exists(facingKey) ? I18n.get(facingKey) : player.facing();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.player.view_label"), muted),
                span(facing, text),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.player.angles", coordinate(player.yaw()), coordinate(player.pitch())),
                        muted)), width, this);
        return lines;
    }

    private List<CardLine> buildSystemLines(KeiSidebarCollector.SystemStatus system, int width) {
        List<CardLine> lines = new ArrayList<>();
        int muted = KeiTheme.textMuted();
        int text = KeiTheme.text();
        String na = I18n.get("kei.sidebar.not_available");
        int fpsColor = system.fps() >= 60 ? KeiTheme.success() : system.fps() >= 30 ? KeiTheme.warning() : KeiTheme.danger();
        String tpsText = system.tps() < 0 ? na : String.format(Locale.ROOT, "%.1f", system.tps());
        int tpsColor = system.tps() < 0 ? muted
                : system.tps() >= 19.5 ? KeiTheme.success() : system.tps() >= 15 ? KeiTheme.warning() : KeiTheme.danger();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.system.fps_label"), muted),
                span(Integer.toString(system.fps()), fpsColor),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.system.tps_label"), muted),
                span(tpsText, tpsColor),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.system.online_label"), muted),
                span(Integer.toString(system.onlinePlayers()), text)), width, this);
        String loadText = system.cpuLoadPercent() < 0
                ? na : String.format(Locale.ROOT, "%.0f%%", system.cpuLoadPercent());
        int loadColor = system.cpuLoadPercent() < 0 ? muted
                : system.cpuLoadPercent() < 60 ? KeiTheme.success()
                : system.cpuLoadPercent() < 85 ? KeiTheme.warning() : KeiTheme.danger();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.system.cpu_label"), muted),
                span(system.cpuName(), text),
                span(I18n.get("kei.sidebar.system.cores_value", system.cpuCores()), muted),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.system.load_label"), muted),
                span(loadText, loadColor)), width, this);
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.system.gpu_label"), muted),
                span(system.gpuName(), text)), width, this);
        double ramRatio = system.systemRamTotal() > 0
                ? system.systemRamUsed() / (double) system.systemRamTotal() : -1;
        String ramPct = ramRatio < 0 ? na : String.format(Locale.ROOT, "%.0f", ramRatio * 100.0);
        int ramColor = ramRatio < 0 ? muted
                : ramRatio < 0.7 ? KeiTheme.success() : ramRatio < 0.9 ? KeiTheme.warning() : KeiTheme.danger();
        addParagraph(lines, List.of(
                span(I18n.get("kei.sidebar.system.memory_label"), muted),
                span(I18n.get("kei.sidebar.system.system_ram_label"), muted),
                span(KeiSidebarCollector.formatBytes(system.systemRamUsed()) + "/"
                        + KeiSidebarCollector.formatBytes(system.systemRamTotal())
                        + " (" + ramPct + "%)", ramColor),
                span(" · ", muted),
                span(I18n.get("kei.sidebar.system.java_ram_label"), muted),
                span(KeiSidebarCollector.formatBytes(system.javaUsed()) + "/"
                        + KeiSidebarCollector.formatBytes(system.javaMax()), text)), width, this);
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

    private String truncateToWidth(String text, int maxWidth) {
        if (text == null || text.isEmpty() || textWidth(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String suffix = "...";
        if (textWidth(suffix) > maxWidth) {
            return "";
        }
        String value = text;
        while (!value.isEmpty() && textWidth(value + suffix) > maxWidth) {
            value = value.substring(0, value.length() - 1);
        }
        return value + suffix;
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
                                    int summaryTop, boolean operatorAction, int maxSummaryWidth, int warningY) {
    }

    private ConfirmationCard confirmationCardLayout(KeiChatController.ConfirmationPrompt pending) {
        boolean operatorAction = !pending.allowSession();
        int maxSummaryWidth = Math.max(40, chatW - 24);
        String summary = pending.summary() == null ? "" : pending.summary();
        int lh = lineHeight();
        int maxLines = ConfirmationCardLayout.maxSummaryLines(this.height, chatY, lh, operatorAction);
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
        int cardH = ConfirmationCardLayout.cardHeight(lines.size(), lh, operatorAction);
        int cardY = ConfirmationCardLayout.cardY(this.height, lines.size(), lh, operatorAction);
        int summaryTop = ConfirmationCardLayout.summaryTop(cardY, lh);
        int warningY = operatorAction ? ConfirmationCardLayout.warningY(this.height, lh) : -1;
        return new ConfirmationCard(cardY, cardH, lines, lh, summaryTop, operatorAction, maxSummaryWidth, warningY);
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
        int cardBorder = operatorAction ? KeiTheme.danger() : accent();
        graphics.fill(chatX, cardY, chatX + chatW, cardY + cardH, KeiTheme.card());
        graphics.fill(chatX, cardY, chatX + chatW, cardY + 1, cardBorder);
        graphics.fill(chatX, cardY + cardH - 1, chatX + chatW, cardY + cardH, cardBorder);
        graphics.fill(chatX, cardY, chatX + 1, cardY + cardH, cardBorder);
        graphics.fill(chatX + chatW - 1, cardY, chatX + chatW, cardY + cardH, cardBorder);
        String title = I18n.get("kei.confirm.title", pending.toolName());
        drawText(graphics, title, chatX + 10, ConfirmationCardLayout.titleY(cardY),
                operatorAction ? KeiTheme.danger() : brightAccent(), true);
        int y = layout.summaryTop();
        for (String line : lines) {
            drawText(graphics, line, chatX + 10, y, KeiTheme.text(), true);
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
            drawText(graphics, warning, chatX + 10, layout.warningY(), KeiTheme.danger(), true);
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
        if (button == 0 && controller != null && headerAllowAllX >= 0
                && mouseX >= headerAllowAllX && mouseX <= headerAllowAllX + headerAllowAllW
                && mouseY >= headerAllowAllY && mouseY <= headerAllowAllY + headerAllowAllH) {
            controller.clearSessionApprovals();
            headerAllowAllX = -1;
            headerAllowAllW = 0;
            return true;
        }
        if (button == 0) {
            for (RailHit hit : railHits) {
                if (mouseX >= hit.x() && mouseX <= hit.x() + hit.w()
                        && mouseY >= hit.y() && mouseY <= hit.y() + hit.h()) {
                    handleRailClick(hit.action());
                    return true;
                }
            }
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

    private void handleRailClick(int action) {
        if (action == 0) {
            toggleSidebarCollapsed();
        } else if (sidebarCollapsed) {
            sidebarCollapsed = false;
            setSectionExpanded(action, true);
            railHits.clear();
            sectionHits.clear();
            recalculateLayout();
            layoutChatControls();
        } else {
            toggleSection(action - 1);
        }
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
