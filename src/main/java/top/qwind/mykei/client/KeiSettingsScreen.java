package top.qwind.mykei.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.fml.ModList;
import org.lwjgl.glfw.GLFW;
import top.qwind.mykei.MyKeiMod;
import top.qwind.mykei.config.KeiColors;
import top.qwind.mykei.config.KeiConfig;

public final class KeiSettingsScreen extends Screen {
    private static final String[] SWATCHES = {
            "#FDA1A0", "#8FB8FF", "#9FE3B0", "#D7A6FF",
            "#F5CE86", "#9ADCF0", "#FF8C8C", "#F8ECEE"
    };
    private static final int[] FONT_SIZES = {85, 100, 115, 130};
    private static final String KOFI_URL = "https://ko-fi.com/qwqwind520";
    private static final String REPO_URL = "https://github.com/Q-wind520/my-KEI";
    private static final int SWATCH_Y = KeiSettingsLayout.SWATCH_Y;
    private static final int APPEARANCE_COL_GAP = 12;
    private static final int APPEARANCE_ROW_LABEL_Y = KeiSettingsLayout.APPEARANCE_ROW_LABEL_Y;
    private static final int APPEARANCE_ROW_Y = KeiSettingsLayout.APPEARANCE_ROW_Y;
    private static final int APPEARANCE_FONT_LABEL_Y = KeiSettingsLayout.FONT_LABEL_Y;
    private static final int APPEARANCE_FONT_OPTION_Y = KeiSettingsLayout.FONT_OPTION_Y;
    private static final int APPEARANCE_PREVIEW_Y = KeiSettingsLayout.PREVIEW_Y;
    private static final int APPEARANCE_SIZE_LABEL_Y = KeiSettingsLayout.SIZE_LABEL_Y;
    private static final int APPEARANCE_SIZE_OPTION_Y = KeiSettingsLayout.SIZE_OPTION_Y;
    private static final int APPEARANCE_NOTE_Y = KeiSettingsLayout.NOTE_Y;
    private static final int PERMISSIONS_LEVEL_Y = KeiSettingsLayout.PERMISSIONS_LEVEL_Y;
    private static final int PERMISSIONS_LEVEL_GAP = KeiSettingsLayout.PERMISSIONS_LEVEL_GAP;
    private static final int PERMISSIONS_CONFIRM_Y = KeiSettingsLayout.PERMISSIONS_CONFIRM_Y;

    private record SwatchHit(int x, int y, int w, int h, String hex) {
    }

    private record ContentWidget(AbstractWidget widget, int baseY) {
    }

    private final KeiScreen parent;
    private int tab;
    private boolean draftsInitialized;
    private String draftProvider = KeiConfig.DEFAULT_PROVIDER;
    private String draftKey = "";
    private String draftUrl = KeiConfig.DEFAULT_API_URL;
    private String draftModel = KeiConfig.DEFAULT_MODEL;
    private boolean showKey;
    private String statusMessage = "";
    private boolean statusError;
    private final List<SwatchHit> swatchHits = new ArrayList<>();
    private final List<ContentWidget> contentWidgets = new ArrayList<>();
    private final List<AbstractWidget> fixedWidgets = new ArrayList<>();
    private int contentScroll;

    private KeiTextField keyBox;
    private KeiTextField urlBox;
    private KeiTextField modelBox;
    private KeiTextField colorHexBox;

    public KeiSettingsScreen(KeiScreen parent) {
        super(Component.literal("KEI OS Settings"));
        this.parent = parent;
    }

    private void initDrafts() {
        if (draftsInitialized) {
            return;
        }
        draftsInitialized = true;
        try {
            draftProvider = KeiConfig.apiProvider();
            draftKey = KeiConfig.apiKey() == null ? "" : KeiConfig.apiKey();
            draftUrl = KeiConfig.apiUrl() == null ? KeiConfig.DEFAULT_API_URL : KeiConfig.apiUrl();
            draftModel = KeiConfig.model() == null ? KeiConfig.DEFAULT_MODEL : KeiConfig.model();
        } catch (RuntimeException ignored) {
            draftProvider = KeiConfig.DEFAULT_PROVIDER;
            draftKey = "";
            draftUrl = KeiConfig.DEFAULT_API_URL;
            draftModel = KeiConfig.DEFAULT_MODEL;
        }
        if ("deepseek".equals(draftProvider)) {
            draftUrl = KeiConfig.DEFAULT_API_URL;
            draftModel = KeiConfig.DEFAULT_MODEL;
        }
    }

    @Override
    protected void init() {
        initDrafts();
        this.clearWidgets();
        swatchHits.clear();
        contentWidgets.clear();
        fixedWidgets.clear();
        int margin = 16;
        int contentW = Math.max(180, this.width - margin * 2);

        int tabGap = 4;
        int tabW = Math.max(56, (contentW - tabGap * 3) / 4);
        String[] tabKeys = {"kei.settings.tab.api", "kei.settings.tab.appearance",
                "kei.settings.tab.permissions", "kei.settings.tab.about"};
        for (int i = 0; i < tabKeys.length; i++) {
            final int index = i;
            KeiButton button = new KeiButton(margin + i * (tabW + tabGap), 32, tabW, 20,
                    KeiAppearance.translatable(tabKeys[i]), b -> switchTab(index), KeiButton.Variant.TAB);
            button.setSelected(tab == i);
            this.addFixed(button);
        }

        KeiButton back = new KeiButton(this.width / 2 - 60, this.height - 26, 120, 20,
                KeiAppearance.translatable("kei.settings.back"), b -> onClose(), KeiButton.Variant.SECONDARY);
        this.addFixed(back);

        if (tab == 0) {
            initApiTab(margin, contentW);
        } else if (tab == 1) {
            initAppearanceTab(margin, contentW);
        } else if (tab == 2) {
            initPermissionTab(margin, contentW);
        } else {
            initAboutTab(margin, contentW);
        }
        updateContentPositions();
    }

    private <T extends AbstractWidget> T addFixed(T widget) {
        fixedWidgets.add(widget);
        return this.addRenderableWidget(widget);
    }

    private <T extends AbstractWidget> T addContent(T widget) {
        contentWidgets.add(new ContentWidget(widget, widget.getY()));
        return this.addRenderableWidget(widget);
    }

    private void updateContentPositions() {
        int lineHeight = KeiAppearance.lineHeight();
        contentScroll = KeiSettingsLayout.clampScroll(contentScroll, this.height, tab, lineHeight);
        int top = KeiSettingsLayout.CONTENT_TOP;
        int bottom = KeiSettingsLayout.contentBottom(this.height);
        for (ContentWidget content : contentWidgets) {
            AbstractWidget widget = content.widget();
            int y = content.baseY() - contentScroll;
            widget.setY(y);
            widget.visible = y + widget.getHeight() > top && y < bottom;
        }
    }

    private void initApiTab(int margin, int contentW) {
        int half = Math.max(80, (contentW - 4) / 2);
        KeiButton deepseek = new KeiButton(margin, 72, half, 20,
                KeiAppearance.literal(I18n.get("kei.settings.provider.deepseek")), b -> {
            draftProvider = "deepseek";
            draftUrl = KeiConfig.DEFAULT_API_URL;
            draftModel = KeiConfig.DEFAULT_MODEL;
            statusMessage = "";
            rebuildWidgets();
        }, KeiButton.Variant.OPTION);
        deepseek.setSelected(usesDeepSeek());
        this.addContent(deepseek);

        KeiButton openai = new KeiButton(margin + half + 4, 72, half, 20,
                KeiAppearance.literal(I18n.get("kei.settings.provider.openai")), b -> {
            if (usesDeepSeek()) {
                draftUrl = KeiConfig.DEFAULT_API_URL;
                draftModel = KeiConfig.DEFAULT_MODEL;
            }
            draftProvider = "openai";
            statusMessage = "";
            rebuildWidgets();
        }, KeiButton.Variant.OPTION);
        openai.setSelected(!usesDeepSeek());
        this.addContent(openai);

        int showW = 74;
        int keyW = Math.max(80, contentW - showW - 4);
        keyBox = new KeiTextField(this.font, margin, 112, keyW, 20,
                KeiAppearance.translatable("kei.settings.api.key"));
        keyBox.setMaxLength(512);
        keyBox.setValue(draftKey);
        keyBox.setResponder(value -> draftKey = value == null ? "" : value);
        keyBox.setFormatter((value, cursor) -> FormattedCharSequence.forward(
                showKey ? (value == null ? "" : value)
                        : "●".repeat(value == null ? 0 : value.codePointCount(0, value.length())),
                KeiAppearance.style()));
        this.addContent(keyBox);

        String showLabel = I18n.get(showKey ? "kei.settings.api.hide" : "kei.settings.api.show");
        this.addContent(new KeiButton(margin + keyW + 4, 112, showW, 20,
                KeiAppearance.literal(showLabel), b -> {
            showKey = !showKey;
            rebuildWidgets();
        }, KeiButton.Variant.SECONDARY));

        if (usesDeepSeek()) {
            this.addContent(new KeiButton(margin, 196, 120, 20,
                    KeiAppearance.translatable("kei.settings.save"), b -> saveApi(), KeiButton.Variant.PRIMARY));
        } else {
            urlBox = new KeiTextField(this.font, margin, 150, contentW, 20,
                    KeiAppearance.translatable("kei.settings.api.url"));
            urlBox.setMaxLength(512);
            urlBox.setHint(KeiAppearance.translatable("kei.settings.api.url_hint"));
            urlBox.setValue(draftUrl == null ? "" : draftUrl);
            urlBox.setResponder(value -> draftUrl = value == null ? "" : value);
            urlBox.setFormatter((value, cursor) -> FormattedCharSequence.forward(value == null ? "" : value,
                    KeiAppearance.style()));
            this.addContent(urlBox);

            modelBox = new KeiTextField(this.font, margin, 188, contentW, 20,
                    KeiAppearance.translatable("kei.settings.api.model"));
            modelBox.setMaxLength(128);
            modelBox.setHint(KeiAppearance.translatable("kei.settings.api.model_hint"));
            modelBox.setValue(draftModel == null ? "" : draftModel);
            modelBox.setResponder(value -> draftModel = value == null ? "" : value);
            modelBox.setFormatter((value, cursor) -> FormattedCharSequence.forward(value == null ? "" : value,
                    KeiAppearance.style()));
            this.addContent(modelBox);

            this.addContent(new KeiButton(margin, 216, 120, 20,
                    KeiAppearance.translatable("kei.settings.save"), b -> saveApi(), KeiButton.Variant.PRIMARY));
        }
    }

    private static int appearanceColumnW(int contentW) {
        return Math.max(80, (contentW - APPEARANCE_COL_GAP) / 2);
    }

    private static int appearanceRightW(int contentW) {
        return Math.max(80, contentW - appearanceColumnW(contentW) - APPEARANCE_COL_GAP);
    }

    private static int appearanceSliderW(int contentW) {
        return Math.max(40, appearanceRightW(contentW) - 44);
    }

    private void initAppearanceTab(int margin, int contentW) {
        int size = 22;
        int gap = 5;
        int count = Math.max(1, Math.min(SWATCHES.length, (contentW + gap) / (size + gap)));
        for (int i = 0; i < count; i++) {
            swatchHits.add(new SwatchHit(margin + i * (size + gap), SWATCH_Y, size, size, SWATCHES[i]));
        }

        int colW = appearanceColumnW(contentW);
        int applyW = 48;
        int hexW = Math.max(40, colW - applyW - 4);
        colorHexBox = new KeiTextField(this.font, margin, APPEARANCE_ROW_Y, hexW, 20,
                KeiAppearance.translatable("kei.settings.theme.custom"));
        colorHexBox.setMaxLength(9);
        colorHexBox.setValue(safeThemeColor());
        colorHexBox.setFormatter((value, cursor) -> FormattedCharSequence.forward(value == null ? "" : value,
                KeiAppearance.style()));
        this.addContent(colorHexBox);
        this.addContent(new KeiButton(margin + hexW + 4, APPEARANCE_ROW_Y, applyW, 20,
                KeiAppearance.translatable("kei.settings.apply"),
                b -> applyTheme(colorHexBox == null ? "" : colorHexBox.getValue()), KeiButton.Variant.SECONDARY));

        int rightX = margin + colW + APPEARANCE_COL_GAP;
        this.addContent(new KeiSlider(rightX, APPEARANCE_ROW_Y, appearanceSliderW(contentW), 20,
                40, 100, 5, safeUiOpacity(), this::applyOpacity));

        int half = Math.max(80, (contentW - 4) / 2);
        KeiButton defaultFont = new KeiButton(margin, APPEARANCE_FONT_OPTION_Y, half, 20,
                KeiAppearance.translatable("kei.settings.font.default"), b -> applyFont("default"),
                KeiButton.Variant.OPTION);
        defaultFont.setSelected("default".equals(safeFontId()));
        this.addContent(defaultFont);

        KeiButton droidFont = new KeiButton(margin + half + 4, APPEARANCE_FONT_OPTION_Y, half, 20,
                KeiAppearance.translatable("kei.settings.font.droid"), b -> applyFont("droid"),
                KeiButton.Variant.OPTION);
        droidFont.setSelected("droid".equals(safeFontId()));
        this.addContent(droidFont);

        int gap4 = 4;
        int sizeButtonW = Math.max(44, (contentW - gap4 * 3) / 4);
        for (int i = 0; i < FONT_SIZES.length; i++) {
            final int sizeValue = FONT_SIZES[i];
            String key = switch (i) {
                case 0 -> "kei.settings.font_size.small";
                case 1 -> "kei.settings.font_size.normal";
                case 2 -> "kei.settings.font_size.large";
                default -> "kei.settings.font_size.xlarge";
            };
            KeiButton sizeButton = new KeiButton(margin + i * (sizeButtonW + gap4),
                    APPEARANCE_SIZE_OPTION_Y, sizeButtonW, 20,
                    KeiAppearance.translatable(key, sizeValue), b -> applyFontSize(sizeValue),
                    KeiButton.Variant.OPTION);
            sizeButton.setSelected(safeFontSize() == sizeValue);
            this.addContent(sizeButton);
        }
    }

    private int confirmSwitchX(int margin) {
        return margin + KeiAppearance.textWidth(this.font,
                I18n.get("kei.settings.permissions.confirm_label")) + 10;
    }

    private void initPermissionTab(int margin, int contentW) {
        String current = safePermission();
        String[] levels = {"observe", "play", "operator"};
        int buttonW = Math.min(170, Math.max(96, contentW / 3));
        for (int i = 0; i < levels.length; i++) {
            final String level = levels[i];
            KeiButton button = new KeiButton(margin, PERMISSIONS_LEVEL_Y + i * PERMISSIONS_LEVEL_GAP,
                    buttonW, 20, KeiAppearance.translatable("kei.settings.permissions." + level),
                    b -> applyPermission(level), KeiButton.Variant.OPTION);
            button.setSelected(level.equals(current));
            this.addContent(button);
        }
        this.addContent(new KeiSwitch(confirmSwitchX(margin), PERMISSIONS_CONFIRM_Y, 32, 16,
                safeConfirmWrites(), KeiAppearance.translatable("kei.settings.permissions.confirm_label"),
                this::applyConfirmWrites));
    }

    private void initAboutTab(int margin, int contentW) {
        int buttonW = Math.min(contentW, 260);
        int x = (this.width - buttonW) / 2;
        this.addContent(new KeiButton(x, 232, buttonW, 20,
                KeiAppearance.translatable("kei.settings.sponsor.kofi"),
                ConfirmLinkScreen.confirmLink(KOFI_URL, this, true), KeiButton.Variant.SECONDARY));
        this.addContent(new KeiButton(x, 258, buttonW, 20,
                KeiAppearance.translatable("kei.settings.sponsor.github"),
                ConfirmLinkScreen.confirmLink(REPO_URL, this, true), KeiButton.Variant.SECONDARY));
    }

    private void switchTab(int newTab) {
        tab = Math.max(0, Math.min(3, newTab));
        statusMessage = "";
        contentScroll = 0;
        rebuildWidgets();
    }

    private boolean usesDeepSeek() {
        return !"openai".equals(draftProvider);
    }

    private void saveApi() {
        String key = draftKey == null ? "" : draftKey.trim();
        if (key.isEmpty()) {
            setStatus(I18n.get("kei.settings.error.key_required"), true);
            return;
        }
        String provider = usesDeepSeek() ? "deepseek" : "openai";
        String url = KeiConfig.DEFAULT_API_URL;
        String model = KeiConfig.DEFAULT_MODEL;
        if ("openai".equals(provider)) {
            url = draftUrl == null ? "" : draftUrl.trim();
            model = draftModel == null ? "" : draftModel.trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                setStatus(I18n.get("kei.settings.error.url_invalid"), true);
                return;
            }
            if (model.isEmpty()) {
                setStatus(I18n.get("kei.settings.error.model_required"), true);
                return;
            }
        }
        try {
            KeiConfig.updateApi(provider, url, key, model);
            draftKey = key;
            setStatus(I18n.get("kei.settings.saved"), false);
        } catch (RuntimeException e) {
            setStatus(I18n.get("kei.settings.error.save", safeMessage(e)), true);
        }
    }

    private void applyPermission(String level) {
        try {
            KeiConfig.updatePermission(level);
            setStatus(I18n.get("kei.settings.permissions.saved"), false);
            rebuildWidgets();
        } catch (RuntimeException e) {
            setStatus(I18n.get("kei.settings.error.save", safeMessage(e)), true);
        }
    }

    private void applyConfirmWrites(boolean value) {
        try {
            KeiConfig.updateConfirmWrites(value);
            setStatus(I18n.get("kei.settings.permissions.saved"), false);
            rebuildWidgets();
        } catch (RuntimeException e) {
            setStatus(I18n.get("kei.settings.error.save", safeMessage(e)), true);
        }
    }

    private void applyTheme(String hex) {
        String normalized = KeiColors.normalizeHex(hex);
        if (normalized == null) {
            setStatus(I18n.get("kei.settings.error.color_invalid"), true);
            return;
        }
        try {
            KeiConfig.updateThemeColor(normalized);
            if (colorHexBox != null) {
                colorHexBox.setValue(normalized);
            }
            setStatus(I18n.get("kei.settings.saved"), false);
        } catch (RuntimeException e) {
            setStatus(I18n.get("kei.settings.error.save", safeMessage(e)), true);
        }
    }

    private void applyFont(String fontId) {
        try {
            KeiConfig.updateFont(fontId, safeFontSize());
            setStatus(I18n.get("kei.settings.saved"), false);
            rebuildWidgets();
        } catch (RuntimeException e) {
            setStatus(I18n.get("kei.settings.error.save", safeMessage(e)), true);
        }
    }

    private void applyFontSize(int size) {
        try {
            KeiConfig.updateFont(safeFontId(), size);
            setStatus(I18n.get("kei.settings.saved"), false);
            rebuildWidgets();
        } catch (RuntimeException e) {
            setStatus(I18n.get("kei.settings.error.save", safeMessage(e)), true);
        }
    }

    private void applyOpacity(int value) {
        try {
            KeiConfig.updateUiOpacity(value);
            setStatus(I18n.get("kei.settings.saved"), false);
        } catch (RuntimeException e) {
            setStatus(I18n.get("kei.settings.error.save", safeMessage(e)), true);
        }
    }

    private void setStatus(String message, boolean error) {
        this.statusMessage = message == null ? "" : message;
        this.statusError = error;
    }

    private static String safeThemeColor() {
        try {
            return KeiConfig.themeColor();
        } catch (RuntimeException e) {
            return KeiConfig.DEFAULT_THEME_COLOR;
        }
    }

    private static String safeFontId() {
        try {
            return KeiConfig.fontId();
        } catch (RuntimeException e) {
            return KeiConfig.DEFAULT_FONT_ID;
        }
    }

    private static int safeFontSize() {
        try {
            return KeiConfig.fontSize();
        } catch (RuntimeException e) {
            return KeiConfig.DEFAULT_FONT_SIZE;
        }
    }

    private static String safePermission() {
        try {
            return KeiConfig.defaultPermission();
        } catch (RuntimeException e) {
            return KeiConfig.DEFAULT_PERMISSION;
        }
    }

    private static boolean safeConfirmWrites() {
        try {
            return KeiConfig.confirmWrites();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static int safeUiOpacity() {
        try {
            return KeiConfig.uiOpacity();
        } catch (RuntimeException e) {
            return KeiConfig.DEFAULT_UI_OPACITY;
        }
    }

    private static String safeMessage(Throwable t) {
        String message = t.getMessage();
        return message == null || message.isBlank() ? t.getClass().getSimpleName() : message;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int accent = KeiTheme.accent();
        graphics.fill(0, 0, this.width, this.height, KeiTheme.bg());
        graphics.fillGradient(0, 0, this.width, 28, KeiTheme.headerTop(), KeiTheme.headerBottom());
        graphics.fill(0, 27, this.width, 28, accent);
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.title"), 12, 8, accent, true);

        int margin = 16;
        int contentW = Math.max(180, this.width - margin * 2);
        int lineHeight = KeiAppearance.lineHeight();
        int viewportTop = KeiSettingsLayout.CONTENT_TOP;
        int viewportBottom = KeiSettingsLayout.contentBottom(this.height);
        int maxScroll = KeiSettingsLayout.maxScroll(this.height, tab, lineHeight);
        contentScroll = KeiSettingsLayout.clampScroll(contentScroll, this.height, tab, lineHeight);
        boolean mouseInViewport = mouseY >= viewportTop && mouseY <= viewportBottom;
        int contentMouseY = mouseInViewport ? mouseY + contentScroll : -1000;

        graphics.enableScissor(0, Math.min(viewportTop, viewportBottom), this.width,
                Math.max(viewportTop, viewportBottom));
        graphics.pose().pushPose();
        graphics.pose().translate(0, -contentScroll, 0);
        if (tab == 0) {
            drawLabel(graphics, "kei.settings.api.provider", margin, 58, KeiTheme.textMuted());
            if (usesDeepSeek()) {
                drawWrapped(graphics, I18n.get("kei.settings.api.deepseek_fixed",
                        KeiConfig.DEFAULT_API_URL, KeiConfig.DEFAULT_MODEL), margin, 136, contentW, 2, KeiTheme.text());
                drawWrapped(graphics, I18n.get("kei.settings.api.deepseek_note"), margin, 162, contentW, 2, KeiTheme.textMuted());
            } else {
                drawLabel(graphics, "kei.settings.api.url", margin, 136, KeiTheme.textMuted());
                drawLabel(graphics, "kei.settings.api.model", margin, 174, KeiTheme.textMuted());
                drawWrapped(graphics, I18n.get("kei.settings.api.openai_note"), margin, 246, contentW, 2, KeiTheme.textMuted());
            }
            drawLabel(graphics, "kei.settings.api.key", margin, 98, KeiTheme.textMuted());
        }

        if (tab == 1) {
            renderAppearance(graphics, margin, contentW, mouseX, contentMouseY);
        }

        if (tab == 2) {
            renderPermissions(graphics, margin, contentW);
        }

        if (tab == 3) {
            drawAbout(graphics, margin, contentW);
        }
        graphics.pose().popPose();

        int widgetMouseY = mouseInViewport ? mouseY : -1000;
        for (ContentWidget content : contentWidgets) {
            AbstractWidget widget = content.widget();
            if (widget.visible) {
                widget.render(graphics, mouseX, widgetMouseY, partialTick);
            }
        }
        graphics.disableScissor();

        if (maxScroll > 0) {
            int trackTop = viewportTop + 2;
            int trackH = Math.max(10, viewportBottom - viewportTop - 4);
            int visibleH = Math.max(1, viewportBottom - viewportTop);
            int totalH = Math.max(visibleH, KeiSettingsLayout.contentExtent(tab, lineHeight) - viewportTop);
            int thumbH = Math.max(12, Math.min(trackH, Math.round(trackH * (float) visibleH / totalH)));
            int thumbY = trackTop + (int) ((long) (trackH - thumbH) * contentScroll / Math.max(1, maxScroll));
            graphics.fill(this.width - 6, thumbY, this.width - 3, thumbY + thumbH, KeiTheme.accent());
        }

        if (!statusMessage.isBlank()) {
            KeiAppearance.draw(graphics, this.font, statusMessage, margin, this.height - 42,
                    statusError ? KeiTheme.danger() : KeiTheme.success(), false);
        }

        for (AbstractWidget widget : fixedWidgets) {
            widget.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    private void renderAppearance(GuiGraphics graphics, int margin, int contentW, int mouseX, int mouseY) {
        drawLabel(graphics, "kei.settings.theme.title", margin, 58, KeiTheme.textMuted());
        String currentTheme = safeThemeColor();
        for (SwatchHit hit : swatchHits) {
            boolean selected = hit.hex().equalsIgnoreCase(currentTheme);
            boolean hovered = mouseX >= hit.x() && mouseX <= hit.x() + hit.w()
                    && mouseY >= hit.y() && mouseY <= hit.y() + hit.h();
            int border = selected ? 0xFFFFFFFF : (hovered ? KeiTheme.accent() : KeiTheme.border());
            int color = KeiColors.parseHex(hit.hex(), 0xFF000000);
            graphics.fill(hit.x() - 1, hit.y() - 1, hit.x() + hit.w() + 1, hit.y() + hit.h() + 1, border);
            graphics.fill(hit.x(), hit.y(), hit.x() + hit.w(), hit.y() + hit.h(), color);
        }

        int colW = appearanceColumnW(contentW);
        int rightX = margin + colW + APPEARANCE_COL_GAP;
        int sliderW = appearanceSliderW(contentW);
        drawLabel(graphics, "kei.settings.theme.custom", margin, APPEARANCE_ROW_LABEL_Y, KeiTheme.textMuted());
        drawLabel(graphics, "kei.settings.opacity.title", rightX, APPEARANCE_ROW_LABEL_Y, KeiTheme.textMuted());
        String opacityValue = I18n.get("kei.settings.opacity.value", safeUiOpacity());
        KeiAppearance.draw(graphics, this.font, opacityValue, rightX + sliderW + 6,
                APPEARANCE_ROW_Y + Math.max(1, (20 - KeiAppearance.lineHeight()) / 2),
                KeiTheme.text(), false);

        drawLabel(graphics, "kei.settings.font.title", margin, APPEARANCE_FONT_LABEL_Y, KeiTheme.textMuted());
        drawWrapped(graphics, I18n.get("kei.settings.font.preview"), margin + 2, APPEARANCE_PREVIEW_Y,
                contentW - 4, 2, KeiTheme.text());
        drawLabel(graphics, "kei.settings.font_size.title", margin, APPEARANCE_SIZE_LABEL_Y, KeiTheme.textMuted());
        drawWrapped(graphics, I18n.get("kei.settings.font.note"), margin, APPEARANCE_NOTE_Y,
                contentW, 3, KeiTheme.textMuted());
    }

    private void renderPermissions(GuiGraphics graphics, int margin, int contentW) {
        drawLabel(graphics, "kei.settings.permissions.title", margin, 58, KeiTheme.textMuted());
        int buttonW = Math.min(170, Math.max(96, contentW / 3));
        int descX = margin + buttonW + 8;
        int descW = Math.max(80, contentW - buttonW - 8);
        String[] levels = {"observe", "play", "operator"};
        for (int i = 0; i < levels.length; i++) {
            int y = PERMISSIONS_LEVEL_Y + i * PERMISSIONS_LEVEL_GAP;
            drawWrappedAt(graphics, I18n.get("kei.settings.permissions." + levels[i] + ".desc"),
                    descX, y + 2, descW, 2, KeiTheme.text());
        }
        drawWrappedAt(graphics, I18n.get("kei.settings.permissions.warning"),
                margin, KeiSettingsLayout.PERMISSIONS_WARN_Y, contentW, 2, KeiTheme.danger());

        drawLabel(graphics, "kei.settings.permissions.confirm_label", margin,
                PERMISSIONS_CONFIRM_Y + 2, KeiTheme.textMuted());
        String toggleText = I18n.get(safeConfirmWrites() ? "kei.settings.toggle.on" : "kei.settings.toggle.off");
        KeiAppearance.draw(graphics, this.font, toggleText, confirmSwitchX(margin) + 32 + 6,
                PERMISSIONS_CONFIRM_Y + 2, safeConfirmWrites() ? KeiTheme.success() : KeiTheme.textMuted(), false);
    }

    private void drawAbout(GuiGraphics graphics, int margin, int contentW) {
        int accent = KeiTheme.accent();
        String version;
        try {
            version = ModList.get().getModContainerById(MyKeiMod.MOD_ID)
                    .map(c -> c.getModInfo().getVersion().toString()).orElse("dev");
        } catch (RuntimeException e) {
            version = "dev";
        }
        int y = 58;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.about.name"), margin, y, accent, true);
        y += 16;
        y = drawWrappedAt(graphics, I18n.get("kei.settings.about.tagline"), margin, y, contentW, 3, KeiTheme.text());
        y += 6;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.about.version", version), margin, y,
                KeiTheme.textMuted(), false);
        y += KeiAppearance.lineHeight() + 2;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.about.author"), margin, y,
                KeiTheme.textMuted(), false);
        y += KeiAppearance.lineHeight() + 2;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.about.license"), margin, y,
                KeiTheme.textMuted(), false);
        y += KeiAppearance.lineHeight() + 8;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.sponsor.title"), margin, y, accent, true);
        y += KeiAppearance.lineHeight() + 2;
        drawWrappedAt(graphics, I18n.get("kei.settings.sponsor.text", "ko-fi.com/qwqwind520"),
                margin, y, contentW, 3, KeiTheme.text());
    }

    private void drawLabel(GuiGraphics graphics, String key, int x, int y, int color) {
        KeiAppearance.draw(graphics, this.font, I18n.get(key), x, y, color, false);
    }

    private void drawWrapped(GuiGraphics graphics, String text, int x, int y, int width, int maxLines, int color) {
        drawWrappedAt(graphics, text, x, y, width, maxLines, color);
    }

    private int drawWrappedAt(GuiGraphics graphics, String text, int x, int y, int width, int maxLines, int color) {
        List<String> lines = KeiAppearance.wrapPlain(this.font, text, width);
        int lineH = KeiAppearance.lineHeight();
        int drawn = 0;
        for (String line : lines) {
            if (drawn >= maxLines) {
                break;
            }
            KeiAppearance.draw(graphics, this.font, line, x, y, color, false);
            y += lineH;
            drawn++;
        }
        return y;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int viewportTop = KeiSettingsLayout.CONTENT_TOP;
        int viewportBottom = KeiSettingsLayout.contentBottom(this.height);
        boolean inViewport = mouseY >= viewportTop && mouseY <= viewportBottom;
        if (button == 0 && tab == 1 && inViewport) {
            int virtualY = (int) Math.round(mouseY) + contentScroll;
            for (SwatchHit hit : swatchHits) {
                if (mouseX >= hit.x() && mouseX <= hit.x() + hit.w()
                        && virtualY >= hit.y() && virtualY <= hit.y() + hit.h()) {
                    applyTheme(hit.hex());
                    return true;
                }
            }
        }
        if (!inViewport && !isOverFixed(mouseX, mouseY)) {
            return false;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isOverFixed(double mouseX, double mouseY) {
        for (AbstractWidget widget : fixedWidgets) {
            if (widget.visible && mouseX >= widget.getX() && mouseX <= widget.getX() + widget.getWidth()
                    && mouseY >= widget.getY() && mouseY <= widget.getY() + widget.getHeight()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollDelta) {
        int viewportTop = KeiSettingsLayout.CONTENT_TOP;
        int viewportBottom = KeiSettingsLayout.contentBottom(this.height);
        if (mouseX >= 0 && mouseX <= this.width && mouseY >= viewportTop && mouseY <= viewportBottom) {
            int maxScroll = KeiSettingsLayout.maxScroll(this.height, tab, KeiAppearance.lineHeight());
            if (maxScroll > 0) {
                int delta = (int) Math.round(scrollDelta * 20);
                int next = Math.max(0, Math.min(maxScroll, contentScroll - delta));
                if (next != contentScroll) {
                    contentScroll = next;
                    updateContentPositions();
                }
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollDelta);
    }

    @Override
    public void setFocused(net.minecraft.client.gui.components.events.GuiEventListener listener) {
        if (listener != null && !this.children().contains(listener)) {
            super.setFocused(null);
            return;
        }
        super.setFocused(listener);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null && parent != null) {
            this.minecraft.setScreen(parent);
        } else {
            super.onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
