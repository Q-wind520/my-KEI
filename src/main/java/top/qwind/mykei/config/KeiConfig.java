package top.qwind.mykei.config;

import net.minecraftforge.common.ForgeConfigSpec;
import top.qwind.mykei.tool.PermissionLevel;

public final class KeiConfig {
    public static final String FILE_NAME = "mykei-client.toml";
    public static final String DEFAULT_API_URL = "https://api.deepseek.com";
    public static final String DEFAULT_MODEL = "deepseek-flash";
    public static final String DEFAULT_PERMISSION = PermissionLevel.OBSERVE.id();

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.ConfigValue<String> API_URL;
    private static final ForgeConfigSpec.ConfigValue<String> API_KEY;
    private static final ForgeConfigSpec.ConfigValue<String> MODEL;
    private static final ForgeConfigSpec.ConfigValue<String> DEFAULT_PERMISSION_VALUE;
    private static final ForgeConfigSpec.ConfigValue<Boolean> CONFIRM_WRITES;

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
}
