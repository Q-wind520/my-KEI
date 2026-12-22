package top.qwind.mykei.action;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;

public final class ActionArgs {
    private ActionArgs() {
    }

    public static BlockPos pos(JsonObject args, String key) {
        if (args == null || !args.has(key) || !args.get(key).isJsonObject()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an object with integer x, y, z");
        }
        JsonObject pos = args.getAsJsonObject(key);
        int x = intField(pos, key, "x");
        int y = intField(pos, key, "y");
        int z = intField(pos, key, "z");
        return new BlockPos(x, y, z);
    }

    private static int intField(JsonObject object, String key, String field) {
        if (!object.has(field)) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an object with integer x, y, z");
        }
        JsonElement element = object.get(field);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an object with integer x, y, z");
        }
        try {
            BigDecimal number = new BigDecimal(element.getAsJsonPrimitive().getAsString());
            long value = number.longValueExact();
            if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Argument '" + key + "' must be an object with integer x, y, z");
            }
            return (int) value;
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an object with integer x, y, z");
        }
    }

    public static Direction direction(JsonObject args, String key, Direction fallback) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be one of up, down, north, south, east, west");
        }
        String raw = element.getAsString().trim().toLowerCase(Locale.ROOT);
        return switch (raw) {
            case "up" -> Direction.UP;
            case "down" -> Direction.DOWN;
            case "north" -> Direction.NORTH;
            case "south" -> Direction.SOUTH;
            case "east" -> Direction.EAST;
            case "west" -> Direction.WEST;
            default -> throw new IllegalArgumentException(
                    "Argument '" + key + "' must be one of up, down, north, south, east, west");
        };
    }

    public static InteractionHand hand(JsonObject args) {
        if (args == null || !args.has("hand") || args.get("hand").isJsonNull()) {
            return InteractionHand.MAIN_HAND;
        }
        JsonElement element = args.get("hand");
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Argument 'hand' must be 'main' or 'offhand'");
        }
        String raw = element.getAsString().trim().toLowerCase(Locale.ROOT);
        return switch (raw) {
            case "main" -> InteractionHand.MAIN_HAND;
            case "offhand" -> InteractionHand.OFF_HAND;
            default -> throw new IllegalArgumentException("Argument 'hand' must be 'main' or 'offhand'");
        };
    }

    public static int intInRange(JsonObject args, String key, int min, int max, int fallback) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return fallback;
        }
        return parseRange(args.get(key), key, min, max);
    }

    public static int requiredInt(JsonObject args, String key, int min, int max) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            throw new IllegalArgumentException("Missing required argument: " + key);
        }
        return parseRange(args.get(key), key, min, max);
    }

    private static int parseRange(JsonElement element, String key, int min, int max) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an integer between " + min + " and " + max);
        }
        int value;
        try {
            BigDecimal number = new BigDecimal(element.getAsJsonPrimitive().getAsString());
            value = number.intValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an integer between " + min + " and " + max);
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an integer between " + min + " and " + max);
        }
        return value;
    }

    public static String requiredString(JsonObject args, String key, int maxLength) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            throw new IllegalArgumentException("Missing required argument: " + key);
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be a string");
        }
        String value = element.getAsString();
        if (value.isBlank()) {
            throw new IllegalArgumentException("Argument '" + key + "' must not be empty");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException("Argument '" + key + "' is too long (max " + maxLength + " chars)");
        }
        return value;
    }
}
