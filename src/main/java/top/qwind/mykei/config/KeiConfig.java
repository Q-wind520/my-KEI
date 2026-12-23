package top.qwind.mykei.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import top.qwind.mykei.tool.PermissionLevel;

public final class KeiConfig {
    public static final String FILE_NAME = "mykei-client.toml";
    public static final String DEFAULT_API_URL = "https://api.deepseek.com";
    public static final String DEFAULT_MODEL = "deepseek-flash";
    public static final String DEFAULT_PERMISSION = PermissionLevel.OBSERVE.id();
    public static final String DEFAULT_WEB_SEARCH_URL = "https://cn.bing.com/search?format=rss&q=%s";
    public static final String DEFAULT_PROVIDER = "deepseek";
    public static final String DEFAULT_THEME_COLOR = "#FDA1A0";
    public static final String DEFAULT_FONT_ID = "default";
    public static final int DEFAULT_FONT_SIZE = 100;
    public static final int DEFAULT_UI_OPACITY = 100;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.ConfigValue<String> API_PROVIDER;
    private static final ForgeConfigSpec.ConfigValue<String> API_URL;
    private static final ForgeConfigSpec.ConfigValue<String> API_KEY;
    private static final ForgeConfigSpec.ConfigValue<String> MODEL;
    private static final ForgeConfigSpec.ConfigValue<String> DEFAULT_PERMISSION_VALUE;
    private static final ForgeConfigSpec.ConfigValue<Boolean> CONFIRM_WRITES;
    private static final ForgeConfigSpec.IntValue MAX_TOOL_ROUNDS;
    private static final ForgeConfigSpec.IntValue REQUEST_TIMEOUT_SECONDS;
    private static final ForgeConfigSpec.IntValue MAX_TOOL_RESULT_CHARS;
    private static final ForgeConfigSpec.ConfigValue<String> WEB_SEARCH_URL;
    private static final ForgeConfigSpec.IntValue WEB_SEARCH_MAX_RESULTS;
    private static final ForgeConfigSpec.ConfigValue<String> THEME_COLOR;
    private static final ForgeConfigSpec.ConfigValue<String> FONT_ID;
    private static final ForgeConfigSpec.IntValue FONT_SIZE;
    private static final ForgeConfigSpec.IntValue UI_OPACITY;

    private static volatile ModConfig activeConfig;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        API_PROVIDER = builder
                .comment("API provider preset: deepseek (only apiKey required) or openai (custom apiUrl/model/key)")
                .define("apiProvider", DEFAULT_PROVIDER,
                        value -> value instanceof String s && ("deepseek".equals(s) || "openai".equals(s)));
        API_URL = builder
                .comment("OpenAI-compatible API base URL")
                .define("apiUrl", DEFAULT_API_URL);
        API_KEY = builder
                .comment("API key (stored in plaintext locally; never log or expose)")
                .define("apiKey", "");
        MODEL = builder
                .comment("Model name")
                .define("model", DEFAULT_MODEL);
        DEFAULT_PERMISSION_VALUE = builder
                .comment("Default permission: observe, play, or operator")
                .define("defaultPermission", DEFAULT_PERMISSION,
                        value -> value instanceof String s && PermissionLevel.isValidId(s));
        CONFIRM_WRITES = builder
                .comment("Confirm every mutating tool call")
                .define("confirmWrites", true);
        MAX_TOOL_ROUNDS = builder
                .comment("Optional safety cap on tool-calling rounds per question; 0 = unlimited (default)")
                .defineInRange("maxToolRounds", 0, 0, 10000);
        REQUEST_TIMEOUT_SECONDS = builder
                .comment("LLM request timeout in seconds")
                .defineInRange("requestTimeoutSeconds", 60, 5, 300);
        MAX_TOOL_RESULT_CHARS = builder
                .comment("Maximum serialized characters returned from one tool call")
                .defineInRange("maxToolResultChars", 8000, 500, 100000);
        WEB_SEARCH_URL = builder
                .comment("Web search URL template; %s is replaced by the URL-encoded query. Bing RSS (format=rss) is preferred; HTML templates fall back to RSS automatically.")
                .define("webSearchUrl", DEFAULT_WEB_SEARCH_URL);
        WEB_SEARCH_MAX_RESULTS = builder
                .comment("Maximum web search results returned")
                .defineInRange("webSearchMaxResults", 5, 1, 10);
        THEME_COLOR = builder
                .comment("KEI OS accent color in #RRGGBB format")
                .define("themeColor", DEFAULT_THEME_COLOR,
                        value -> value instanceof String s && KeiColors.normalizeHex(s) != null);
        FONT_ID = builder
                .comment("KEI OS font: default (Minecraft font) or droid (bundled Droid Sans Fallback with smoother CJK glyphs)")
                .define("fontId", DEFAULT_FONT_ID,
                        value -> value instanceof String s && ("default".equals(s) || "droid".equals(s)));
        FONT_SIZE = builder
                .comment("KEI OS text scale percentage (80-140)")
                .defineInRange("fontSize", DEFAULT_FONT_SIZE, 80, 140);
        UI_OPACITY = builder
                .comment("KEI OS surface opacity percentage (40-100); text and borders stay opaque")
                .defineInRange("uiOpacity", DEFAULT_UI_OPACITY, 40, 100);
        SPEC = builder.build();
    }

    private KeiConfig() {
    }

    public static void attach(ModConfig config) {
        if (config != null && config.getType() == ModConfig.Type.CLIENT && config.getSpec() == SPEC) {
            activeConfig = config;
        }
    }

    public static void save() {
        ModConfig config = activeConfig;
        if (config != null) {
            config.save();
        }
    }

    public static String apiProvider() {
        String provider = API_PROVIDER.get();
        if ("openai".equals(provider)) {
            return "openai";
        }
        String url = apiUrl();
        String model = model();
        if (!DEFAULT_API_URL.equals(url) || !DEFAULT_MODEL.equals(model)) {
            return "openai";
        }
        return "deepseek";
    }

    public static String apiUrl() {
        return API_URL.get();
    }

    public static String apiKey() {
        return API_KEY.get();
    }

    public static String model() {
        return MODEL.get();
    }

    public static String defaultPermission() {
        return DEFAULT_PERMISSION_VALUE.get();
    }

    public static PermissionLevel permissionLevel() {
        return PermissionLevel.parseOrDefault(DEFAULT_PERMISSION_VALUE.get(), PermissionLevel.OBSERVE);
    }

    public static boolean confirmWrites() {
        return CONFIRM_WRITES.get();
    }

    public static int maxToolRounds() {
        return MAX_TOOL_ROUNDS.get();
    }

    public static int requestTimeoutSeconds() {
        return REQUEST_TIMEOUT_SECONDS.get();
    }

    public static int maxToolResultChars() {
        return MAX_TOOL_RESULT_CHARS.get();
    }

    public static String webSearchUrl() {
        return WEB_SEARCH_URL.get();
    }

    public static int webSearchMaxResults() {
        return WEB_SEARCH_MAX_RESULTS.get();
    }

    public static String themeColor() {
        String value = KeiColors.normalizeHex(THEME_COLOR.get());
        return value == null ? DEFAULT_THEME_COLOR : value;
    }

    public static String fontId() {
        String value = FONT_ID.get();
        return "droid".equals(value) ? "droid" : "default";
    }

    public static int fontSize() {
        return Math.max(80, Math.min(140, FONT_SIZE.get()));
    }

    public static int uiOpacity() {
        return snapUiOpacity(UI_OPACITY.get());
    }

    private static int snapUiOpacity(int value) {
        int clamped = Math.max(40, Math.min(100, value));
        return 40 + Math.round((clamped - 40) / 5.0f) * 5;
    }

    public static void updateApi(String provider, String apiUrl, String apiKey, String model) {
        String normalizedProvider = "openai".equals(provider) ? "openai" : "deepseek";
        String url = normalizedProvider.equals("deepseek") ? DEFAULT_API_URL
                : (apiUrl == null || apiUrl.isBlank() ? DEFAULT_API_URL : apiUrl.trim());
        String modelName = normalizedProvider.equals("deepseek") ? DEFAULT_MODEL
                : (model == null || model.isBlank() ? DEFAULT_MODEL : model.trim());
        API_PROVIDER.set(normalizedProvider);
        API_URL.set(url);
        API_KEY.set(apiKey == null ? "" : apiKey.trim());
        MODEL.set(modelName);
        save();
    }

    public static void updatePermission(String level) {
        if (!PermissionLevel.isValidId(level)) {
            throw new IllegalArgumentException("Invalid permission level: " + level);
        }
        DEFAULT_PERMISSION_VALUE.set(level);
        save();
    }

    public static void updateConfirmWrites(boolean value) {
        CONFIRM_WRITES.set(value);
        save();
    }

    public static void updateThemeColor(String hex) {
        String normalized = KeiColors.normalizeHex(hex);
        if (normalized == null) {
            throw new IllegalArgumentException("Invalid theme color");
        }
        THEME_COLOR.set(normalized);
        save();
    }

    public static void updateFont(String fontId, int fontSize) {
        String normalizedFont = "droid".equals(fontId) ? "droid" : "default";
        int clamped = Math.max(80, Math.min(140, fontSize));
        FONT_ID.set(normalizedFont);
        FONT_SIZE.set(clamped);
        save();
    }

    public static void updateUiOpacity(int opacity) {
        UI_OPACITY.set(snapUiOpacity(opacity));
        save();
    }
}
