package top.qwind.mykei.tool.settings;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ConfigListTool implements KeiTool {
    private static final Gson GSON = new Gson();

    private final ForgeConfigAccess forge;

    public ConfigListTool(ForgeConfigAccess forge) {
        this.forge = forge;
    }

    @Override
    public String name() {
        return "config.list";
    }

    @Override
    public String description() {
        return "List loaded Forge mod configs and their values (sensitive keys redacted). Supports mod/type "
                + "filters, config and entry offset/limit paging; results stay valid JSON under the result limit. "
                + "Use config.read for a full raw file.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject mod = new JsonObject();
        mod.addProperty("type", "string");
        mod.addProperty("description", "Filter by mod id");
        properties.add("mod", mod);
        JsonObject type = new JsonObject();
        type.addProperty("type", "string");
        type.addProperty("description", "Filter by config type: client, common or server");
        properties.add("type", type);
        JsonObject offset = new JsonObject();
        offset.addProperty("type", "integer");
        offset.addProperty("description", "Start offset in the filtered config list (default 0)");
        properties.add("offset", offset);
        JsonObject limit = new JsonObject();
        limit.addProperty("type", "integer");
        limit.addProperty("description", "Maximum configs per page (default 10, max 20)");
        properties.add("limit", limit);
        JsonObject entriesOffset = new JsonObject();
        entriesOffset.addProperty("type", "integer");
        entriesOffset.addProperty("description", "Entry start offset inside each config (default 0)");
        properties.add("entriesOffset", entriesOffset);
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
            String mod = optionalString(args, "mod");
            String type = optionalString(args, "type");
            int offset = Math.max(0, optionalInt(args, "offset", 0));
            int limit = Math.max(1, Math.min(20, optionalInt(args, "limit", 10)));
            int entriesOffset = Math.max(0, optionalInt(args, "entriesOffset", 0));
            int maxChars = ctx == null ? ToolContext.DEFAULT_MAX_RESULT_CHARS : ctx.maxResultChars();
            int budget = Math.max(96, maxChars - 160);
            JsonArray all = forge.list();
            List<JsonObject> filtered = new ArrayList<>();
            if (all != null) {
                for (JsonElement element : all) {
                    if (element == null || !element.isJsonObject()) {
                        continue;
                    }
                    JsonObject config = element.getAsJsonObject();
                    String modId = config.has("mod") ? config.get("mod").getAsString() : "";
                    String configType = config.has("type") ? config.get("type").getAsString() : "";
                    if (mod != null && !mod.isBlank() && !modId.equalsIgnoreCase(mod.trim())) {
                        continue;
                    }
                    if (type != null && !type.isBlank() && !configType.equalsIgnoreCase(type.trim())) {
                        continue;
                    }
                    filtered.add(config);
                }
            }
            int total = filtered.size();
            JsonObject data = new JsonObject();
            data.addProperty("total", total);
            data.addProperty("offset", offset);
            data.addProperty("limit", limit);
            JsonArray page = new JsonArray();
            data.add("configs", page);
            int index = offset;
            if (offset < total) {
                while (index < total && page.size() < limit) {
                    JsonObject candidate = filtered.get(index).deepCopy();
                    JsonArray entries = candidate.has("entries") && candidate.get("entries").isJsonArray()
                            ? candidate.getAsJsonArray("entries") : new JsonArray();
                    candidate.add("entries", new JsonArray());
                    page.add(candidate);
                    if (serializedSize(data, index + 1) > budget) {
                        page.remove(page.size() - 1);
                        break;
                    }
                    JsonArray kept = new JsonArray();
                    candidate.add("entries", kept);
                    int start = Math.min(entriesOffset, entries.size());
                    int i = start;
                    while (i < entries.size()) {
                        kept.add(entries.get(i));
                        if (serializedSize(data, index + 1) + 220 > budget) {
                            kept.remove(kept.size() - 1);
                            break;
                        }
                        i++;
                    }
                    if (start > 0) {
                        candidate.addProperty("entriesOffset", start);
                    }
                    candidate.addProperty("entriesTotal", entries.size());
                    candidate.addProperty("entriesReturned", kept.size());
                    if (start + kept.size() < entries.size()) {
                        candidate.addProperty("entriesTruncated", true);
                        candidate.addProperty("nextEntriesOffset", start + kept.size());
                    }
                    while (!kept.isEmpty() && serializedSize(data, index + 1) > budget) {
                        kept.remove(kept.size() - 1);
                        candidate.addProperty("entriesReturned", kept.size());
                        if (start + kept.size() < entries.size()) {
                            candidate.addProperty("entriesTruncated", true);
                            candidate.addProperty("nextEntriesOffset", start + kept.size());
                        } else {
                            candidate.remove("entriesTruncated");
                            candidate.remove("nextEntriesOffset");
                        }
                    }
                    if (serializedSize(data, index + 1) > budget) {
                        // Metadata alone exceeded the budget; remove the candidate rather than produce invalid JSON.
                        page.remove(page.size() - 1);
                        break;
                    }
                    index++;
                }
            }
            if (index < total) {
                data.addProperty("nextOffset", index);
            }
            return ToolResult.ok(data);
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
