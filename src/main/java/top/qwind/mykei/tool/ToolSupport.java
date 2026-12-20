package top.qwind.mykei.tool;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public final class ToolSupport {
    private ToolSupport() {
    }

    public static JsonObject objectSchema() {
        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        return schema;
    }

    public static String errorMessage(Throwable throwable) {
        if (throwable == null) {
            return "Unknown error";
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }

    public static int intArg(JsonObject args, String key, int defaultValue) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return defaultValue;
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an integer");
        }
        return element.getAsInt();
    }

    public static String stringArg(JsonObject args, String key, String defaultValue) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return defaultValue;
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be a string");
        }
        return element.getAsString();
    }

    public static boolean boolArg(JsonObject args, String key, boolean defaultValue) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return defaultValue;
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be a boolean");
        }
        return element.getAsBoolean();
    }
}
