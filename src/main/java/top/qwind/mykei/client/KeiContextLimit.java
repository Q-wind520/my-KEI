package top.qwind.mykei.client;

import java.util.Locale;

final class KeiContextLimit {
    static final int DEFAULT_LIMIT = 128_000;

    private KeiContextLimit() {
    }

    static int forModel(String model) {
        if (model == null) {
            return DEFAULT_LIMIT;
        }
        String name = model.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) {
            return DEFAULT_LIMIT;
        }
        if (name.contains("gemini")) {
            return 1_000_000;
        }
        if (name.contains("claude")) {
            return 200_000;
        }
        if (name.contains("deepseek")) {
            return 128_000;
        }
        if (name.contains("gpt-5") || name.contains("gpt-4.1") || name.contains("gpt-4o")
                || name.contains("o3") || name.contains("o4")) {
            return 128_000;
        }
        return DEFAULT_LIMIT;
    }
}
