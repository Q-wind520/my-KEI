package top.qwind.mykei.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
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
    private static final int COLOR_BG = 0xF2100D12;
    private static final int COLOR_PANEL = 0xFF140E13;
    private static final int COLOR_HEADER_TOP = 0xFF2E1D25;
    private static final int COLOR_HEADER_BOTTOM = 0xFF1C1318;
    private static final int COLOR_BORDER = 0xFF4A2E38;
    private static final int COLOR_TEXT = 0xFFF8ECEE;
    private static final int COLOR_MUTED = 0xFFC9AEAF;
    private static final int COLOR_CARD = 0xFF1B1318;
    private static final int COLOR_ERROR = 0xFFFF8C8C;
    private static final int COLOR_SUCCESS = 0xFF9FE3B0;
    private static final String[] SWATCHES = {
            "#FDA1A0", "#8FB8FF", "#9FE3B0", "#D7A6FF",
            "#F5CE86", "#9ADCF0", "#FF8C8C", "#F8ECEE"
    };
    private static final int[] FONT_SIZES = {85, 100, 115, 130};
    private static final String KOFI_URL = "https://ko-fi.com/qwqwind520";
    private static final String REPO_URL = "https://github.com/Q-wind520/my-KEI";

    private record SwatchHit(int x, int y, int w, int h, String hex) {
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

    private EditBox keyBox;
    private EditBox urlBox;
    private EditBox modelBox;
    private EditBox colorHexBox;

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
        int margin = 16;
        int contentW = Math.max(180, this.width - margin * 2);

        int tabGap = 4;
        int tabW = Math.max(56, (contentW - tabGap * 3) / 4);
        String[] tabKeys = {"kei.settings.tab.api", "kei.settings.tab.appearance",
                "kei.settings.tab.permissions", "kei.settings.tab.about"};
        for (int i = 0; i < tabKeys.length; i++) {
            final int index = i;
            String label = (tab == i ? "● " : "○ ") + I18n.get(tabKeys[i]);
            Button button = Button.builder(KeiAppearance.literal(label), b -> switchTab(index))
                    .bounds(margin + i * (tabW + tabGap), 32, tabW, 18).build();
            this.addRenderableWidget(button);
        }

        Button back = Button.builder(KeiAppearance.translatable("kei.settings.back"), b -> onClose())
                .bounds(this.width / 2 - 60, this.height - 26, 120, 20).build();
        this.addRenderableWidget(back);

        if (tab == 0) {
            initApiTab(margin, contentW);
        } else if (tab == 1) {
            initAppearanceTab(margin, contentW);
        } else if (tab == 2) {
            initPermissionTab(margin, contentW);
        } else {
            initAboutTab(margin, contentW);
        }
    }

    private void initApiTab(int margin, int contentW) {
        int half = Math.max(80, (contentW - 4) / 2);
        String deepseekLabel = (usesDeepSeek() ? "● " : "○ ") + I18n.get("kei.settings.provider.deepseek");
        String openaiLabel = (!usesDeepSeek() ? "● " : "○ ") + I18n.get("kei.settings.provider.openai");
        this.addRenderableWidget(Button.builder(KeiAppearance.literal(deepseekLabel), b -> {
            draftProvider = "deepseek";
            draftUrl = KeiConfig.DEFAULT_API_URL;
            draftModel = KeiConfig.DEFAULT_MODEL;
            statusMessage = "";
            rebuildWidgets();
        }).bounds(margin, 72, half, 18).build());
        this.addRenderableWidget(Button.builder(KeiAppearance.literal(openaiLabel), b -> {
            if (usesDeepSeek()) {
                draftUrl = KeiConfig.DEFAULT_API_URL;
                draftModel = KeiConfig.DEFAULT_MODEL;
            }
            draftProvider = "openai";
            statusMessage = "";
            rebuildWidgets();
        }).bounds(margin + half + 4, 72, half, 18).build());

        int showW = 74;
        int keyW = Math.max(80, contentW - showW - 4);
        keyBox = new EditBox(this.font, margin, 112, keyW, 18, KeiAppearance.translatable("kei.settings.api.key"));
        keyBox.setMaxLength(512);
        keyBox.setValue(draftKey);
        keyBox.setResponder(value -> draftKey = value == null ? "" : value);
        keyBox.setFormatter((value, cursor) -> FormattedCharSequence.forward(
                showKey ? (value == null ? "" : value)
                        : "●".repeat(value == null ? 0 : value.codePointCount(0, value.length())),
                KeiAppearance.style()));
        this.addRenderableWidget(keyBox);

        String showLabel = I18n.get(showKey ? "kei.settings.api.hide" : "kei.settings.api.show");
        this.addRenderableWidget(Button.builder(KeiAppearance.literal(showLabel), b -> {
            showKey = !showKey;
            rebuildWidgets();
        }).bounds(margin + keyW + 4, 112, showW, 18).build());

        if (usesDeepSeek()) {
            this.addRenderableWidget(Button.builder(KeiAppearance.translatable("kei.settings.save"), b -> saveApi())
                    .bounds(margin, 196, 120, 20).build());
        } else {
            urlBox = new EditBox(this.font, margin, 150, contentW, 18, KeiAppearance.translatable("kei.settings.api.url"));
            urlBox.setMaxLength(512);
            urlBox.setHint(KeiAppearance.translatable("kei.settings.api.url_hint"));
            urlBox.setValue(draftUrl == null ? "" : draftUrl);
            urlBox.setResponder(value -> draftUrl = value == null ? "" : value);
            urlBox.setFormatter((value, cursor) -> FormattedCharSequence.forward(value == null ? "" : value,
                    KeiAppearance.style()));
            this.addRenderableWidget(urlBox);

            modelBox = new EditBox(this.font, margin, 188, contentW, 18,
                    KeiAppearance.translatable("kei.settings.api.model"));
            modelBox.setMaxLength(128);
            modelBox.setHint(KeiAppearance.translatable("kei.settings.api.model_hint"));
            modelBox.setValue(draftModel == null ? "" : draftModel);
            modelBox.setResponder(value -> draftModel = value == null ? "" : value);
            modelBox.setFormatter((value, cursor) -> FormattedCharSequence.forward(value == null ? "" : value,
                    KeiAppearance.style()));
            this.addRenderableWidget(modelBox);

            this.addRenderableWidget(Button.builder(KeiAppearance.translatable("kei.settings.save"), b -> saveApi())
                    .bounds(margin, 216, 120, 20).build());
        }
    }

    private void initAppearanceTab(int margin, int contentW) {
        int size = 22;
        int gap = 5;
        int count = Math.max(1, Math.min(SWATCHES.length, (contentW + gap) / (size + gap)));
        for (int i = 0; i < count; i++) {
            swatchHits.add(new SwatchHit(margin + i * (size + gap), 74, size, size, SWATCHES[i]));
        }

        int applyW = 72;
        int hexW = Math.max(90, contentW - applyW - 4);
        colorHexBox = new EditBox(this.font, margin, 120, hexW, 18,
                KeiAppearance.translatable("kei.settings.theme.custom"));
        colorHexBox.setMaxLength(9);
        colorHexBox.setValue(safeThemeColor());
        colorHexBox.setFormatter((value, cursor) -> FormattedCharSequence.forward(value == null ? "" : value,
                KeiAppearance.style()));
        this.addRenderableWidget(colorHexBox);
        this.addRenderableWidget(Button.builder(KeiAppearance.translatable("kei.settings.apply"),
                b -> applyTheme(colorHexBox == null ? "" : colorHexBox.getValue()))
                .bounds(margin + hexW + 4, 120, applyW, 18).build());

        int half = Math.max(80, (contentW - 4) / 2);
        String defaultLabel = ("default".equals(safeFontId()) ? "● " : "○ ") + I18n.get("kei.settings.font.default");
        String droidLabel = ("droid".equals(safeFontId()) ? "● " : "○ ") + I18n.get("kei.settings.font.droid");
        this.addRenderableWidget(Button.builder(KeiAppearance.literal(defaultLabel), b -> applyFont("default"))
                .bounds(margin, 162, half, 18).build());
        this.addRenderableWidget(Button.builder(KeiAppearance.literal(droidLabel), b -> applyFont("droid"))
                .bounds(margin + half + 4, 162, half, 18).build());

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
            boolean selected = safeFontSize() == sizeValue;
            String label = (selected ? "● " : "○ ") + I18n.get(key, sizeValue);
            this.addRenderableWidget(Button.builder(KeiAppearance.literal(label),
                    b -> applyFontSize(sizeValue))
                    .bounds(margin + i * (sizeButtonW + gap4), 236, sizeButtonW, 18).build());
        }
    }

    private void initPermissionTab(int margin, int contentW) {
        String current = safePermission();
        String[] levels = {"observe", "play", "operator"};
        int buttonW = Math.min(170, Math.max(96, contentW / 3));
        for (int i = 0; i < levels.length; i++) {
            final String level = levels[i];
            String label = (level.equals(current) ? "● " : "○ ") + I18n.get("kei.settings.permissions." + level);
            this.addRenderableWidget(Button.builder(KeiAppearance.literal(label), b -> applyPermission(level))
                    .bounds(margin, 72 + i * 26, buttonW, 18).build());
        }
        boolean confirm = safeConfirmWrites();
        String confirmLabel = I18n.get(confirm ? "kei.settings.permissions.confirm_on"
                : "kei.settings.permissions.confirm_off");
        this.addRenderableWidget(Button.builder(KeiAppearance.literal(confirmLabel), b -> toggleConfirmWrites())
                .bounds(margin, 196, Math.min(contentW, 320), 18).build());
    }

    private void initAboutTab(int margin, int contentW) {
        int buttonW = Math.min(contentW, 260);
        int x = (this.width - buttonW) / 2;
        this.addRenderableWidget(Button.builder(KeiAppearance.translatable("kei.settings.sponsor.kofi"),
                ConfirmLinkScreen.confirmLink(KOFI_URL, this, true))
                .bounds(x, 232, buttonW, 20).build());
        this.addRenderableWidget(Button.builder(KeiAppearance.translatable("kei.settings.sponsor.github"),
                ConfirmLinkScreen.confirmLink(REPO_URL, this, true))
                .bounds(x, 258, buttonW, 20).build());
    }

    private void switchTab(int newTab) {
        tab = Math.max(0, Math.min(3, newTab));
        statusMessage = "";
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

    private void toggleConfirmWrites() {
        try {
            KeiConfig.updateConfirmWrites(!safeConfirmWrites());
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

    private static String safeMessage(Throwable t) {
        String message = t.getMessage();
        return message == null || message.isBlank() ? t.getClass().getSimpleName() : message;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int accent = KeiAppearance.accent();
        graphics.fill(0, 0, this.width, this.height, COLOR_BG);
        graphics.fill(0, 0, this.width, 28, COLOR_HEADER_TOP);
        graphics.fillGradient(0, 0, this.width, 28, COLOR_HEADER_TOP, COLOR_HEADER_BOTTOM);
        graphics.fill(0, 27, this.width, 28, accent);
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.title"), 12, 8, accent, true);

        int margin = 16;
        int contentW = Math.max(180, this.width - margin * 2);
        if (tab == 0) {
            drawLabel(graphics, "kei.settings.api.provider", margin, 58, COLOR_MUTED);
            if (usesDeepSeek()) {
                drawWrapped(graphics, I18n.get("kei.settings.api.deepseek_fixed",
                        KeiConfig.DEFAULT_API_URL, KeiConfig.DEFAULT_MODEL), margin, 136, contentW, 2, COLOR_TEXT);
                drawWrapped(graphics, I18n.get("kei.settings.api.deepseek_note"), margin, 162, contentW, 2, COLOR_MUTED);
            } else {
                drawLabel(graphics, "kei.settings.api.url", margin, 136, COLOR_MUTED);
                drawLabel(graphics, "kei.settings.api.model", margin, 174, COLOR_MUTED);
                drawWrapped(graphics, I18n.get("kei.settings.api.openai_note"), margin, 246, contentW, 2, COLOR_MUTED);
            }
            drawLabel(graphics, "kei.settings.api.key", margin, 98, COLOR_MUTED);
        }

        if (tab == 1) {
            drawLabel(graphics, "kei.settings.theme.title", margin, 58, COLOR_MUTED);
            String currentTheme = safeThemeColor();
            for (SwatchHit hit : swatchHits) {
                int color = KeiColors.parseHex(hit.hex(), 0xFF000000);
                graphics.fill(hit.x() - 1, hit.y() - 1, hit.x() + hit.w() + 1, hit.y() + hit.h() + 1,
                        hit.hex().equalsIgnoreCase(currentTheme) ? 0xFFFFFFFF : COLOR_BORDER);
                graphics.fill(hit.x(), hit.y(), hit.x() + hit.w(), hit.y() + hit.h(), color);
            }
            drawLabel(graphics, "kei.settings.theme.custom", margin, 104, COLOR_MUTED);
            drawLabel(graphics, "kei.settings.font.title", margin, 146, COLOR_MUTED);
            drawWrapped(graphics, I18n.get("kei.settings.font.preview"), margin + 2, 190, contentW - 4, 2, COLOR_TEXT);
            drawLabel(graphics, "kei.settings.font_size.title", margin, 220, COLOR_MUTED);
            drawWrapped(graphics, I18n.get("kei.settings.font.note"), margin, 262, contentW, 3, COLOR_MUTED);
        }

        if (tab == 2) {
            renderPermissions(graphics, margin, contentW);
        }

        if (tab == 3) {
            drawAbout(graphics, margin, contentW);
        }

        if (!statusMessage.isBlank()) {
            KeiAppearance.draw(graphics, this.font, statusMessage, margin, this.height - 42,
                    statusError ? COLOR_ERROR : COLOR_SUCCESS, false);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderPermissions(GuiGraphics graphics, int margin, int contentW) {
        drawLabel(graphics, "kei.settings.permissions.title", margin, 58, COLOR_MUTED);
        int buttonW = Math.min(170, Math.max(96, contentW / 3));
        int descX = margin + buttonW + 8;
        int descW = Math.max(80, contentW - buttonW - 8);
        String[] levels = {"observe", "play", "operator"};
        for (int i = 0; i < levels.length; i++) {
            int y = 72 + i * 26;
            drawWrappedAt(graphics, I18n.get("kei.settings.permissions." + levels[i] + ".desc"),
                    descX, y + 2, descW, 2, COLOR_TEXT);
        }
        int y = drawWrappedAt(graphics, I18n.get("kei.settings.permissions.warning"),
                margin, 156, contentW, 2, COLOR_ERROR);
        y += 4;
        boolean confirm = safeConfirmWrites();
        drawWrappedAt(graphics, I18n.get(confirm ? "kei.settings.permissions.confirm_on"
                : "kei.settings.permissions.confirm_off"), margin, 184, contentW, 1,
                confirm ? COLOR_SUCCESS : COLOR_MUTED);
    }

    private void drawAbout(GuiGraphics graphics, int margin, int contentW) {
        int accent = KeiAppearance.accent();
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
        y = drawWrappedAt(graphics, I18n.get("kei.settings.about.tagline"), margin, y, contentW, 3, COLOR_TEXT);
        y += 6;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.about.version", version), margin, y, COLOR_MUTED, false);
        y += KeiAppearance.lineHeight() + 2;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.about.author"), margin, y, COLOR_MUTED, false);
        y += KeiAppearance.lineHeight() + 2;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.about.license"), margin, y, COLOR_MUTED, false);
        y += KeiAppearance.lineHeight() + 8;
        KeiAppearance.draw(graphics, this.font, I18n.get("kei.settings.sponsor.title"), margin, y, accent, true);
        y += KeiAppearance.lineHeight() + 2;
        drawWrappedAt(graphics, I18n.get("kei.settings.sponsor.text", "ko-fi.com/qwqwind520"),
                margin, y, contentW, 3, COLOR_TEXT);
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
        if (button == 0 && tab == 1) {
            for (SwatchHit hit : swatchHits) {
                if (mouseX >= hit.x() && mouseX <= hit.x() + hit.w()
                        && mouseY >= hit.y() && mouseY <= hit.y() + hit.h()) {
                    applyTheme(hit.hex());
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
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
