package top.qwind.mykei.tool.game;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class SettingsGetTool implements KeiTool {
    private static final Gson GSON = new Gson();
    private static final int DATA_BUDGET = 7400;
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
                + "The catalog supports section/key filters and offset/limit paging to stay within result limits.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject section = new JsonObject();
        section.addProperty("type", "string");
        section.addProperty("description", "Optional catalog category filter: video, mouse, sound, chat, misc or controls");
        properties.add("section", section);
        JsonObject key = new JsonObject();
        key.addProperty("type", "string");
        key.addProperty("description", "Optional catalog key filter (case-insensitive substring)");
        properties.add("key", key);
        JsonObject offset = new JsonObject();
        offset.addProperty("type", "integer");
        offset.addProperty("description", "Catalog page start offset (default 0)");
        properties.add("offset", offset);
        JsonObject limit = new JsonObject();
        limit.addProperty("type", "integer");
        limit.addProperty("description", "Catalog page size (default 20, max 100)");
        properties.add("limit", limit);
        schema.add("properties", properties);
        return schema;
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            JsonObject raw = queries.settings();
            JsonElement catalogElement = raw == null ? null : raw.get("catalog");
            if (catalogElement == null || !catalogElement.isJsonArray()) {
                return ToolResult.ok(raw);
            }
            JsonObject out = raw.deepCopy();
            String section = optionalString(args, "section");
            String keyFilter = optionalString(args, "key");
            int offset = Math.max(0, optionalInt(args, "offset", 0));
            int limit = Math.max(1, Math.min(100, optionalInt(args, "limit", 20)));
            List<JsonObject> matching = new ArrayList<>();
            for (JsonElement element : catalogElement.getAsJsonArray()) {
                if (element == null || !element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                String category = entry.has("category") ? entry.get("category").getAsString() : "";
                String entryKey = entry.has("key") ? entry.get("key").getAsString() : "";
                if (section != null && !section.isBlank() && !category.equalsIgnoreCase(section.trim())) {
                    continue;
                }
                if (keyFilter != null && !keyFilter.isBlank()
                        && !entryKey.toLowerCase(Locale.ROOT).contains(keyFilter.trim().toLowerCase(Locale.ROOT))) {
                    continue;
                }
                matching.add(entry);
            }
            out.addProperty("catalogTotal", matching.size());
            out.addProperty("catalogOffset", offset);
            out.addProperty("catalogLimit", limit);
            JsonArray page = new JsonArray();
            out.add("catalog", page);
            int index = offset;
            while (index < matching.size() && page.size() < limit) {
                page.add(matching.get(index));
                if (serializedSize(out, index + 1) > DATA_BUDGET) {
                    page.remove(page.size() - 1);
                    if (page.isEmpty() && index < matching.size()) {
                        // Always return at least one entry so the caller can make progress.
                        page.add(matching.get(index));
                        index++;
                    }
                    break;
                }
                index++;
            }
            if (index < matching.size()) {
                out.addProperty("nextOffset", index);
            }
            return ToolResult.ok(out);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static int serializedSize(JsonObject data, int nextOffset) {
        JsonObject copy = data.deepCopy();
        copy.addProperty("nextOffset", nextOffset);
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
