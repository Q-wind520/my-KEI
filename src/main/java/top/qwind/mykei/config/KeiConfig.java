package top.qwind.mykei.config;

import net.minecraftforge.common.ForgeConfigSpec;
import top.qwind.mykei.tool.PermissionLevel;

public final class KeiConfig {
    public static final String FILE_NAME = "mykei-client.toml";
    public static final String DEFAULT_API_URL = "https://api.deepseek.com";
    public static final String DEFAULT_MODEL = "deepseek-flash";
    public static final String DEFAULT_PERMISSION = PermissionLevel.OBSERVE.id();
    public static final String DEFAULT_WEB_SEARCH_URL = "https://cn.bing.com/search?q=%s";

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.ConfigValue<String> API_URL;
    private static final ForgeConfigSpec.ConfigValue<String> API_KEY;
    private static final ForgeConfigSpec.ConfigValue<String> MODEL;
    private static final ForgeConfigSpec.ConfigValue<String> DEFAULT_PERMISSION_VALUE;
    private static final ForgeConfigSpec.ConfigValue<Boolean> CONFIRM_WRITES;
    private static final ForgeConfigSpec.IntValue MAX_TOOL_ROUNDS;
    private static final ForgeConfigSpec.IntValue REQUEST_TIMEOUT_SECONDS;
    private static final ForgeConfigSpec.IntValue MAX_HISTORY_MESSAGES;
    private static final ForgeConfigSpec.IntValue MAX_TOOL_RESULT_CHARS;
    private static final ForgeConfigSpec.ConfigValue<String> WEB_SEARCH_URL;
    private static final ForgeConfigSpec.IntValue WEB_SEARCH_MAX_RESULTS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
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
                .comment("Maximum tool-calling rounds per question")
                .defineInRange("maxToolRounds", 8, 1, 32);
        REQUEST_TIMEOUT_SECONDS = builder
                .comment("LLM request timeout in seconds")
                .defineInRange("requestTimeoutSeconds", 60, 5, 300);
        MAX_HISTORY_MESSAGES = builder
                .comment("Maximum previous chat messages sent to the model")
                .defineInRange("maxHistoryMessages", 20, 0, 100);
        MAX_TOOL_RESULT_CHARS = builder
                .comment("Maximum serialized characters returned from one tool call")
                .defineInRange("maxToolResultChars", 8000, 500, 100000);
        WEB_SEARCH_URL = builder
                .comment("Web search URL template; %s is replaced by the URL-encoded query")
                .define("webSearchUrl", DEFAULT_WEB_SEARCH_URL);
        WEB_SEARCH_MAX_RESULTS = builder
                .comment("Maximum web search results returned")
                .defineInRange("webSearchMaxResults", 5, 1, 10);
        SPEC = builder.build();
    }

    private KeiConfig() {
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

    public static boolean confirmWrites() {
        return CONFIRM_WRITES.get();
    }

    public static int maxToolRounds() {
        return MAX_TOOL_ROUNDS.get();
    }

    public static int requestTimeoutSeconds() {
        return REQUEST_TIMEOUT_SECONDS.get();
    }

    public static int maxHistoryMessages() {
        return MAX_HISTORY_MESSAGES.get();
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
}
