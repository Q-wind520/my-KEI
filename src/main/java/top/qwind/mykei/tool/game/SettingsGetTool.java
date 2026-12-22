package top.qwind.mykei.tool.game;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class SettingsGetTool implements KeiTool {
    private static final Gson GSON = new Gson();
    private final GameQueries queries;

    public SettingsGetTool(GameQueries queries) {
        this.queries = queries;
    }

    @Override
    public String name() {
        return "settings.get";
    }

    @Override
    public String description() {
        return "Read current Minecraft client options and the option catalog (keys, types, ranges, apply mode). "
                + "Both current values (options) and the catalog are filtered/paged with offset/limit to stay "
                + "within the configured result limit as valid JSON.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject section = new JsonObject();
        section.addProperty("type", "string");
        section.addProperty("description", "Optional category filter: video, mouse, sound, chat, misc or controls");
        properties.add("section", section);
        JsonObject key = new JsonObject();
        key.addProperty("type", "string");
        key.addProperty("description", "Optional key filter (case-insensitive substring) applied to options and catalog");
        properties.add("key", key);
        JsonObject offset = new JsonObject();
        offset.addProperty("type", "integer");
        offset.addProperty("description", "Catalog page start offset (alias for catalogOffset; default 0)");
        properties.add("offset", offset);
        JsonObject limit = new JsonObject();
        limit.addProperty("type", "integer");
        limit.addProperty("description", "Catalog page size (alias for catalogLimit; default 20, max 100)");
        properties.add("limit", limit);
        JsonObject catalogOffset = new JsonObject();
        catalogOffset.addProperty("type", "integer");
        catalogOffset.addProperty("description", "Catalog page start offset (default 0)");
        properties.add("catalogOffset", catalogOffset);
        JsonObject catalogLimit = new JsonObject();
        catalogLimit.addProperty("type", "integer");
        catalogLimit.addProperty("description", "Catalog page size (default 20, max 100)");
        properties.add("catalogLimit", catalogLimit);
        JsonObject optionsOffset = new JsonObject();
        optionsOffset.addProperty("type", "integer");
        optionsOffset.addProperty("description", "Current-values (options) page start offset (default 0)");
        properties.add("optionsOffset", optionsOffset);
        JsonObject optionsLimit = new JsonObject();
        optionsLimit.addProperty("type", "integer");
        optionsLimit.addProperty("description", "Current-values (options) page size (default 25, max 100)");
        properties.add("optionsLimit", optionsLimit);
        schema.add("properties", properties);
        return schema;
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            JsonObject raw = queries.settings();
            if (raw == null) {
                return ToolResult.ok(null);
            }
            JsonElement catalogElement = raw.get("catalog");
            JsonElement optionsElement = raw.get("options");
            if (catalogElement == null || !catalogElement.isJsonArray()) {
                return ToolResult.ok(raw);
            }
            JsonObject out = raw.deepCopy();
            JsonElement rawOptions = out.remove("options");
            JsonElement rawCatalog = out.remove("catalog");
            String section = optionalString(args, "section");
            String keyFilter = optionalString(args, "key");
            int catalogOffset = Math.max(0, optionalInt(args, "catalogOffset",
                    optionalInt(args, "offset", 0)));
            int catalogLimit = Math.max(1, Math.min(100, optionalInt(args, "catalogLimit",
                    optionalInt(args, "limit", 20))));
            int optionsOffset = Math.max(0, optionalInt(args, "optionsOffset", 0));
            int optionsLimit = Math.max(1, Math.min(100, optionalInt(args, "optionsLimit", 25)));

            Map<String, String> categoryByKey = new LinkedHashMap<>();
            List<JsonObject> matchingCatalog = new ArrayList<>();
            for (JsonElement element : rawCatalog.getAsJsonArray()) {
                if (element == null || !element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                String category = entry.has("category") ? entry.get("category").getAsString() : "";
                String entryKey = entry.has("key") ? entry.get("key").getAsString() : "";
                if (!entryKey.isEmpty() && !category.isEmpty()) {
                    categoryByKey.put(entryKey, category);
                }
                if (!matches(section, category, keyFilter, entryKey)) {
                    continue;
                }
                matchingCatalog.add(entry);
            }
            List<Map.Entry<String, JsonElement>> matchingOptions = new ArrayList<>();
            if (rawOptions != null && rawOptions.isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : rawOptions.getAsJsonObject().entrySet()) {
                    String optionKey = entry.getKey();
                    String category = categoryByKey.get(optionKey);
                    if (section != null && !section.isBlank()) {
                        if (category == null || !category.equalsIgnoreCase(section.trim())) {
                            continue;
                        }
                    }
                    if (keyFilter != null && !keyFilter.isBlank()
                            && !optionKey.toLowerCase(Locale.ROOT)
                            .contains(keyFilter.trim().toLowerCase(Locale.ROOT))) {
                        continue;
                    }
                    matchingOptions.add(entry);
                }
            }

            out.addProperty("optionsTotal", matchingOptions.size());
            out.addProperty("optionsOffset", optionsOffset);
            out.addProperty("optionsLimit", optionsLimit);
            out.addProperty("catalogTotal", matchingCatalog.size());
            out.addProperty("catalogOffset", catalogOffset);
            out.addProperty("catalogLimit", catalogLimit);
            JsonObject optionsPage = new JsonObject();
            out.add("options", optionsPage);
            JsonArray catalogPage = new JsonArray();
            out.add("catalog", catalogPage);

            int maxChars = ctx == null ? ToolContext.DEFAULT_MAX_RESULT_CHARS : ctx.maxResultChars();
            int budget = Math.max(96, maxChars - 140);
            int baseSize = serializedSize(out, optionsOffset, catalogOffset);
            int optionsBudget = baseSize + Math.max(64, Math.max(0, budget - baseSize) * 2 / 5);
            int oi = optionsOffset;
            while (oi < matchingOptions.size() && optionsPage.size() < optionsLimit) {
                Map.Entry<String, JsonElement> entry = matchingOptions.get(oi);
                optionsPage.add(entry.getKey(), entry.getValue());
                if (serializedSize(out, oi + 1, catalogOffset) > Math.min(budget, optionsBudget)) {
                    optionsPage.remove(entry.getKey());
                    break;
                }
                oi++;
            }
            if (oi < matchingOptions.size()) {
                out.addProperty("nextOptionsOffset", oi);
            }
            int ci = catalogOffset;
            while (ci < matchingCatalog.size() && catalogPage.size() < catalogLimit) {
                catalogPage.add(matchingCatalog.get(ci));
                if (serializedSize(out, oi, ci + 1) > budget) {
                    catalogPage.remove(catalogPage.size() - 1);
                    break;
                }
                ci++;
            }
            if (ci < matchingCatalog.size()) {
                out.addProperty("nextOffset", ci);
            }
            return ToolResult.ok(out);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static boolean matches(String section, String category, String keyFilter, String entryKey) {
        if (section != null && !section.isBlank() && !category.equalsIgnoreCase(section.trim())) {
            return false;
        }
        return keyFilter == null || keyFilter.isBlank()
                || entryKey.toLowerCase(Locale.ROOT).contains(keyFilter.trim().toLowerCase(Locale.ROOT));
    }

    private static int serializedSize(JsonObject data, int nextOptionsOffset, int nextCatalogOffset) {
        JsonObject copy = data.deepCopy();
        if (nextOptionsOffset < 0) {
            copy.remove("nextOptionsOffset");
        } else {
            copy.addProperty("nextOptionsOffset", nextOptionsOffset);
        }
        if (nextCatalogOffset < 0) {
            copy.remove("nextOffset");
        } else {
            copy.addProperty("nextOffset", nextCatalogOffset);
        }
        return GSON.toJson(copy).length();
    }

    private static String optionalString(JsonObject args, String key) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return null;
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be a string");
        }
        return element.getAsString();
    }

    private static int optionalInt(JsonObject args, String key, int fallback) {
        if (args == null || !args.has(key) || args.get(key).isJsonNull()) {
            return fallback;
        }
        JsonElement element = args.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Argument '" + key + "' must be an integer");
        }
        return element.getAsInt();
    }
}
