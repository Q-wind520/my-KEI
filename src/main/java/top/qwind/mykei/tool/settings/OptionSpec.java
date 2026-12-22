package top.qwind.mykei.tool.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

public record OptionSpec(String key, String category, OptionType type, List<String> enumValues,
                         Double min, Double max, String applyMode, String description) {
    public enum OptionType {
        INT, DOUBLE, BOOL, ENUM, STRING, KEYBIND
    }

    public OptionSpec {
        enumValues = enumValues == null ? List.of() : List.copyOf(enumValues);
    }

    public static JsonElement validate(OptionSpec spec, JsonElement value) {
        if (spec == null) {
            throw new IllegalArgumentException("Option spec is missing");
        }
        if (value == null || value.isJsonNull()) {
            throw new IllegalArgumentException("Invalid value for '" + spec.key() + "': value is required");
        }
        return switch (spec.type()) {
            case INT -> validateInt(spec, value);
            case DOUBLE -> validateDouble(spec, value);
            case BOOL -> validateBool(spec, value);
            case ENUM -> validateEnum(spec, value);
            case STRING -> validateString(spec, value);
            case KEYBIND -> validateKeybind(spec, value);
        };
    }

    private static JsonElement validateInt(OptionSpec spec, JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw invalid(spec, "an integer");
        }
        BigDecimal number;
        try {
            number = new BigDecimal(value.getAsJsonPrimitive().getAsString());
        } catch (NumberFormatException e) {
            throw invalid(spec, "an integer");
        }
        long longValue;
        try {
            longValue = number.longValueExact();
        } catch (ArithmeticException e) {
            throw invalid(spec, "an integer");
        }
        if (longValue < Integer.MIN_VALUE || longValue > Integer.MAX_VALUE) {
            throw invalid(spec, "an integer");
        }
        if (spec.min() != null && longValue < spec.min()) {
            throw invalid(spec, "an integer >= " + spec.min().longValue());
        }
        if (spec.max() != null && longValue > spec.max()) {
            throw invalid(spec, "an integer <= " + spec.max().longValue());
        }
        return new JsonPrimitive((int) longValue);
    }

    private static JsonElement validateDouble(OptionSpec spec, JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw invalid(spec, "a number");
        }
        double number = value.getAsDouble();
        if (!Double.isFinite(number)) {
            throw invalid(spec, "a finite number");
        }
        if (spec.min() != null && number < spec.min()) {
            throw invalid(spec, "a number >= " + spec.min());
        }
        if (spec.max() != null && number > spec.max()) {
            throw invalid(spec, "a number <= " + spec.max());
        }
        return new JsonPrimitive(number);
    }

    private static JsonElement validateBool(OptionSpec spec, JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw invalid(spec, "true or false");
        }
        return new JsonPrimitive(value.getAsBoolean());
    }

    private static JsonElement validateEnum(OptionSpec spec, JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw invalid(spec, "one of " + spec.enumValues());
        }
        String raw = value.getAsString();
        for (String allowed : spec.enumValues()) {
            if (allowed.equalsIgnoreCase(raw)) {
                return new JsonPrimitive(allowed);
            }
        }
        throw invalid(spec, "one of " + spec.enumValues());
    }

    private static JsonElement validateString(OptionSpec spec, JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw invalid(spec, "a string");
        }
        return new JsonPrimitive(value.getAsString());
    }

    private static JsonElement validateKeybind(OptionSpec spec, JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw invalid(spec, "a keybind like key.keyboard.g, key.mouse.left or none");
        }
        String raw = value.getAsString().trim().toLowerCase(Locale.ROOT);
        if ("none".equals(raw) || "key.keyboard.unknown".equals(raw)) {
            return new JsonPrimitive("none");
        }
        if (!raw.matches("key\\.(keyboard|mouse)\\.[a-z0-9_.]+") || raw.length() > 64) {
            throw invalid(spec, "a keybind like key.keyboard.g, key.mouse.left or none");
        }
        return new JsonPrimitive(raw);
    }

    private static IllegalArgumentException invalid(OptionSpec spec, String expected) {
        return new IllegalArgumentException("Invalid value for '" + spec.key() + "': expected " + expected);
    }
}
