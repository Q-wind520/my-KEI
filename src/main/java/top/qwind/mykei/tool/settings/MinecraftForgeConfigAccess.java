package top.qwind.mykei.tool.settings;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import top.qwind.mykei.config.SecretRedactor;
import top.qwind.mykei.util.KeiThreads;

public final class MinecraftForgeConfigAccess implements ForgeConfigAccess {
    @Override
    public JsonArray list() throws Exception {
        return KeiThreads.callClient(() -> {
            JsonArray out = new JsonArray();
            for (ModConfig config : allConfigs()) {
                if (isProtectedConfig(config.getModId(), config.getFileName())) {
                    continue;
                }
                JsonObject item = new JsonObject();
                item.addProperty("mod", config.getModId());
                item.addProperty("type", typeName(config));
                item.addProperty("file", config.getFileName());
                JsonArray entries = new JsonArray();
                JsonObject unsupported = new JsonObject();
                if (config.getSpec() instanceof ForgeConfigSpec) {
                    for (PathValue pv : sortedValues(config)) {
                        JsonObject entry = new JsonObject();
                        entry.addProperty("path", pv.path());
                        boolean sensitive = ConfigWriteGuard.isSensitiveKey(pv.path());
                        entry.add("value", sensitive ? new JsonPrimitive("***")
                                : redactJson(configValueJson(pv.value()::get, false)));
                        entry.addProperty("sensitive", sensitive);
                        entries.add(entry);
                    }
                } else {
                    item.addProperty("unsupported", true);
                }
                item.add("entries", entries);
                out.add(item);
            }
            return out;
        });
    }

    @Override
    public JsonObject describe(String mod, String type, String path) throws Exception {
        return KeiThreads.callClient(() -> {
            ModConfig config = findConfig(mod, type);
            ForgeConfigSpec.ConfigValue<?> value = findValue(config, path);
            String canonicalPath = String.join(".", value.getPath());
            boolean sensitive = ConfigWriteGuard.isSensitiveKey(canonicalPath);
            JsonObject out = new JsonObject();
            out.addProperty("mod", config.getModId());
            out.addProperty("type", typeName(config));
            out.addProperty("path", canonicalPath);
            out.add("value", sensitive ? new JsonPrimitive("***") : redactJson(safeValue(value.get())));
            out.addProperty("sensitive", sensitive);
            return out;
        });
    }

    @Override
    public JsonObject describeRaw(String mod, String type, String path) throws Exception {
        return KeiThreads.callClient(() -> {
            ModConfig config = findConfig(mod, type);
            ForgeConfigSpec.ConfigValue<?> value = findValue(config, path);
            String canonicalPath = String.join(".", value.getPath());
            boolean sensitive = ConfigWriteGuard.isSensitiveKey(canonicalPath);
            JsonObject out = new JsonObject();
            out.addProperty("mod", config.getModId());
            out.addProperty("type", typeName(config));
            out.addProperty("path", canonicalPath);
            out.add("value", sensitive ? new JsonPrimitive("***") : safeValue(value.get()));
            out.addProperty("sensitive", sensitive);
            return out;
        });
    }

    @Override
    public JsonObject setValue(String mod, String type, String path, JsonElement value) throws Exception {
        return KeiThreads.callClient(() -> {
            ModConfig config = findConfig(mod, type);
            ForgeConfigSpec.ConfigValue<?> configValue = findValue(config, path);
            String canonicalPath = String.join(".", configValue.getPath());
            if (ConfigWriteGuard.isSensitiveKey(canonicalPath)) {
                throw new IllegalArgumentException("Sensitive config keys cannot be written: " + canonicalPath);
            }
            Object oldValue = configValue.get();
            Object converted = fromJson(value, oldValue);
            setRaw(configValue, converted);
            config.save();
            Object readBack = configValue.get();
            JsonElement expected = toJson(converted);
            JsonElement actual = toJson(readBack);
            if (!expected.equals(actual)) {
                throw new IllegalStateException("Config value did not apply (expected " + expected + ", got " + actual + ")");
            }
            JsonObject out = new JsonObject();
            out.add("oldValue", redactJson(toJson(oldValue)));
            out.add("newValue", redactJson(expected));
            out.addProperty("apply", "mod-dependent");
            return out;
        });
    }

    @Override
    public JsonObject restoreValue(String mod, String type, String path, JsonElement oldValue) throws Exception {
        return setValue(mod, type, path, oldValue);
    }

    @Override
    public Path fileOf(String mod, String type) throws Exception {
        return KeiThreads.callClient(() -> findConfig(mod, type).getFullPath());
    }

    public static JsonElement redactJson(JsonElement element) {
        if (element == null) {
            return JsonNull.INSTANCE;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return new JsonPrimitive(SecretRedactor.redactSensitivePatterns(element.getAsString()));
        }
        if (element.isJsonArray()) {
            JsonArray copy = new JsonArray();
            for (JsonElement child : element.getAsJsonArray()) {
                copy.add(redactJson(child));
            }
            return copy;
        }
        if (element.isJsonObject()) {
            JsonObject copy = new JsonObject();
            for (String key : element.getAsJsonObject().keySet()) {
                copy.add(key, redactJson(element.getAsJsonObject().get(key)));
            }
            return copy;
        }
        return element;
    }

    static JsonElement configValueJson(java.util.function.Supplier<?> getter, boolean sensitive) {
        if (sensitive) {
            return new JsonPrimitive("***");
        }
        Object value = null;
        if (getter != null) {
            try {
                value = getter.get();
            } catch (RuntimeException ignored) {
            }
        }
        return safeValue(value);
    }

    public static JsonElement toJson(Object value) {
        if (value == null) {
            return JsonNull.INSTANCE;
        }
        if (value instanceof JsonElement json) {
            return json;
        }
        if (value instanceof Boolean bool) {
            return new JsonPrimitive(bool);
        }
        if (value instanceof Number number) {
            if (number instanceof Float f) {
                return new JsonPrimitive(f.doubleValue());
            }
            return new JsonPrimitive(number);
        }
        if (value instanceof String text) {
            return new JsonPrimitive(text);
        }
        if (value instanceof Enum<?> enumValue) {
            return new JsonPrimitive(enumValue.name());
        }
        if (value instanceof Iterable<?> iterable) {
            JsonArray array = new JsonArray();
            for (Object item : iterable) {
                array.add(toJson(item));
            }
            return array;
        }
        if (value.getClass().isArray()) {
            JsonArray array = new JsonArray();
            int length = java.lang.reflect.Array.getLength(value);
            for (int i = 0; i < length; i++) {
                array.add(toJson(java.lang.reflect.Array.get(value, i)));
            }
            return array;
        }
        throw new IllegalArgumentException("Unsupported config value type: " + value.getClass().getName());
    }

    public static Object fromJson(JsonElement json, Object reference) {
        if (json == null || json.isJsonNull()) {
            throw new IllegalArgumentException("Config value must not be null");
        }
        if (reference instanceof Boolean) {
            if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isBoolean()) {
                throw invalidType("a boolean", json);
            }
            return json.getAsBoolean();
        }
        if (reference instanceof Integer) {
            return toBigDecimal(json, "an integer").intValueExact();
        }
        if (reference instanceof Long) {
            return toBigDecimal(json, "an integer").longValueExact();
        }
        if (reference instanceof Double) {
            requireNumber(json);
            double number = json.getAsDouble();
            if (!Double.isFinite(number)) {
                throw invalidType("a finite number", json);
            }
            return number;
        }
        if (reference instanceof Float) {
            requireNumber(json);
            return (float) json.getAsDouble();
        }
        if (reference instanceof String) {
            if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
                throw invalidType("a string", json);
            }
            return json.getAsString();
        }
        if (reference instanceof Enum<?> enumValue) {
            if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
                throw invalidType("an enum constant", json);
            }
            String raw = json.getAsString();
            for (Object constant : enumValue.getDeclaringClass().getEnumConstants()) {
                if (((Enum<?>) constant).name().equalsIgnoreCase(raw)) {
                    return constant;
                }
            }
            throw new IllegalArgumentException("Unknown enum value '" + raw + "'");
        }
        if (reference instanceof List<?> list) {
            if (!json.isJsonArray()) {
                throw invalidType("a list", json);
            }
            Object sample = list.isEmpty() ? null : list.get(0);
            List<Object> converted = new ArrayList<>();
            for (JsonElement element : json.getAsJsonArray()) {
                if (sample != null) {
                    converted.add(fromJson(element, sample));
                } else {
                    converted.add(simpleJsonValue(element));
                }
            }
            return converted;
        }
        throw new IllegalArgumentException("Unsupported config value type: "
                + (reference == null ? "null" : reference.getClass().getName()));
    }

    private static Object simpleJsonValue(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive()) {
            throw invalidType("a primitive value", element);
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        if (primitive.isNumber()) {
            String raw = primitive.getAsString();
            if (raw.indexOf('.') >= 0 || raw.indexOf('e') >= 0 || raw.indexOf('E') >= 0) {
                return primitive.getAsDouble();
            }
            try {
                long value = Long.parseLong(raw);
                if (value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) {
                    return (int) value;
                }
                return value;
            } catch (NumberFormatException e) {
                return primitive.getAsDouble();
            }
        }
        return primitive.getAsString();
    }

    private static BigDecimal toBigDecimal(JsonElement json, String expected) {
        requireNumber(json);
        BigDecimal number;
        try {
            number = new BigDecimal(json.getAsJsonPrimitive().getAsString());
        } catch (NumberFormatException e) {
            throw invalidType(expected, json);
        }
        try {
            number.longValueExact();
        } catch (ArithmeticException e) {
            throw invalidType(expected, json);
        }
        return number;
    }

    private static void requireNumber(JsonElement json) {
        if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isNumber()) {
            throw invalidType("a number", json);
        }
    }

    private static IllegalArgumentException invalidType(String expected, JsonElement actual) {
        return new IllegalArgumentException("Invalid config value: expected " + expected + ", got " + actual);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setRaw(ForgeConfigSpec.ConfigValue<?> value, Object converted) {
        ((ForgeConfigSpec.ConfigValue) value).set(converted);
    }

    private static JsonElement safeValue(Object value) {
        try {
            return toJson(value);
        } catch (RuntimeException e) {
            return new JsonPrimitive(String.valueOf(value));
        }
    }

    private static String typeName(ModConfig config) {
        return config.getType().name().toLowerCase(Locale.ROOT);
    }

    private static ModConfig findConfig(String mod, String type) {
        if (mod == null || mod.isBlank()) {
            throw new IllegalArgumentException("Config mod id is required");
        }
        List<ModConfig> matches = new ArrayList<>();
        for (ModConfig config : allConfigs()) {
            if (!config.getModId().equalsIgnoreCase(mod.trim())) {
                continue;
            }
            if (type != null && !type.isBlank() && !typeName(config).equalsIgnoreCase(type.trim())) {
                continue;
            }
            matches.add(config);
        }
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Unknown mod config: " + mod
                    + (type == null || type.isBlank() ? "" : " (" + type + ")"));
        }
        if (matches.size() > 1) {
            throw new IllegalArgumentException("Ambiguous mod config for " + mod
                    + "; specify type (client/common/server)");
        }
        ModConfig found = matches.get(0);
        if (isProtectedConfig(found.getModId(), found.getFileName())) {
            throw new IllegalArgumentException("mykei-client.toml is protected; use KEI OS settings");
        }
        return found;
    }

    public static boolean isProtectedConfig(String modId, String fileName) {
        return (modId != null && "mykei".equalsIgnoreCase(modId))
                || (fileName != null && "mykei-client.toml".equalsIgnoreCase(fileName));
    }

    private static ForgeConfigSpec.ConfigValue<?> findValue(ModConfig config, String path) {
        if (!(config.getSpec() instanceof ForgeConfigSpec)) {
            throw new IllegalArgumentException("Config " + config.getModId() + " is not a ForgeConfigSpec config");
        }
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Config path is required");
        }
        String wanted = path.trim();
        for (ForgeConfigSpec.ConfigValue<?> value : configValues(config)) {
            if (String.join(".", value.getPath()).equals(wanted)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Config key not found: " + wanted + " in "
                + config.getModId() + "/" + typeName(config));
    }

    private record PathValue(String path, ForgeConfigSpec.ConfigValue<?> value) {
    }

    private static List<PathValue> sortedValues(ModConfig config) {
        List<PathValue> out = new ArrayList<>();
        for (ForgeConfigSpec.ConfigValue<?> value : configValues(config)) {
            out.add(new PathValue(String.join(".", value.getPath()), value));
        }
        out.sort(Comparator.comparing(PathValue::path));
        return out;
    }

    private static List<ForgeConfigSpec.ConfigValue<?>> configValues(ModConfig config) {
        if (!(config.getSpec() instanceof ForgeConfigSpec spec)) {
            return List.of();
        }
        List<ForgeConfigSpec.ConfigValue<?>> out = new ArrayList<>();
        try {
            collectValues(spec.getValues(), out,
                    java.util.Collections.newSetFromMap(new IdentityHashMap<>()));
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    private static void collectValues(Object node, List<ForgeConfigSpec.ConfigValue<?>> out, Set<Object> seen) {
        if (node == null || !seen.add(node)) {
            return;
        }
        if (node instanceof ForgeConfigSpec.ConfigValue<?> value) {
            out.add(value);
            return;
        }
        if (node instanceof Collection<?> collection) {
            for (Object child : collection) {
                collectValues(child, out, seen);
            }
            return;
        }
        if (node instanceof Map<?, ?> map) {
            for (Object child : map.values()) {
                collectValues(child, out, seen);
            }
            return;
        }
        if (node instanceof UnmodifiableConfig config) {
            try {
                for (Object child : config.valueMap().values()) {
                    collectValues(child, out, seen);
                }
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static List<ModConfig> allConfigs() {
        Map<String, ModConfig> byKey = new LinkedHashMap<>();
        ConfigTracker tracker = ConfigTracker.INSTANCE;
        try {
            Map<ModConfig.Type, Set<ModConfig>> sets = tracker.configSets();
            if (sets != null) {
                for (Set<ModConfig> set : sets.values()) {
                    if (set != null) {
                        for (ModConfig config : set) {
                            putConfig(byKey, config);
                        }
                    }
                }
            }
        } catch (RuntimeException ignored) {
        }
        try {
            for (ModConfig config : tracker.fileMap().values()) {
                putConfig(byKey, config);
            }
        } catch (RuntimeException ignored) {
        }
        List<ModConfig> list = new ArrayList<>(byKey.values());
        list.sort(Comparator.comparing(ModConfig::getModId)
                .thenComparing(MinecraftForgeConfigAccess::typeName)
                .thenComparing(ModConfig::getFileName));
        return list;
    }

    private static void putConfig(Map<String, ModConfig> byKey, ModConfig config) {
        if (config == null || config.getModId() == null || config.getType() == null) {
            return;
        }
        String key = config.getModId() + "|" + config.getType().name() + "|" + config.getFileName();
        byKey.putIfAbsent(key, config);
    }
}
