package top.qwind.mykei.tool.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class SettingsManager {
    private final OptionsAccess options;
    private final ForgeConfigAccess forge;
    private final RawConfigService raw;
    private final BackupStore backups;

    public SettingsManager(OptionsAccess options, ForgeConfigAccess forge, RawConfigService raw, BackupStore backups) {
        this.options = options;
        this.forge = forge;
        this.raw = raw;
        this.backups = backups;
    }

    public JsonObject get() throws Exception {
        JsonObject out = new JsonObject();
        out.add("options", options.snapshot());
        out.add("catalog", options.catalog());
        return out;
    }

    public String previewSet(String key, JsonElement value) {
        try {
            JsonObject snapshot = options.snapshot();
            if (key == null || !snapshot.has(key)) {
                throw new IllegalArgumentException("Unknown option: " + key);
            }
            JsonElement old = snapshot.get(key);
            OptionSpec spec = specFor(key);
            JsonElement validated = OptionSpec.validate(spec, value);
            return "settings.set " + key + ": " + old + " -> " + validated + " (" + spec.applyMode() + ")";
        } catch (Exception e) {
            return "Invalid settings.set: " + safeMessage(e);
        }
    }

    public JsonObject setOption(String key, JsonElement value) throws Exception {
        JsonObject snapshot = options.snapshot();
        if (key == null || !snapshot.has(key)) {
            throw new IllegalArgumentException("Unknown option: " + key);
        }
        JsonElement old = snapshot.get(key);
        OptionSpec spec = specFor(key);
        JsonElement validated = OptionSpec.validate(spec, value);
        Path file = options.optionsFile();
        Path toCopy = file != null && Files.isRegularFile(file) ? file : null;
        BackupStore.BackupRef backup = backups.create("options", Map.of("file", "options.txt"),
                List.of(new SettingChange("option", key, old, validated, spec.applyMode())), toCopy, "options.txt");
        try {
            OptionsAccess.OptionChange change = options.apply(key, validated);
            JsonObject out = new JsonObject();
            out.addProperty("key", key);
            out.add("oldValue", old);
            out.add("newValue", change != null && change.newValue() != null ? change.newValue() : validated);
            out.addProperty("apply", change != null && change.applyMode() != null ? change.applyMode() : spec.applyMode());
            out.addProperty("backupId", backup.id());
            List<String> conflicts = options.keybindConflicts(key, validated);
            if (conflicts != null && !conflicts.isEmpty()) {
                JsonArray conflictArray = new JsonArray();
                conflicts.forEach(conflictArray::add);
                out.add("conflicts", conflictArray);
                out.addProperty("conflictWarning", "Key binding conflicts with: " + String.join(", ", conflicts));
            }
            return out;
        } catch (Exception e) {
            String rollbackNote = "";
            try {
                options.apply(key, old);
                rollbackNote = " (auto-rollback attempted)";
            } catch (Exception rollbackError) {
                rollbackNote = " (auto-rollback failed: " + safeMessage(rollbackError) + ")";
            }
            throw new IllegalStateException(safeMessage(e) + rollbackNote + " [backup " + backup.id() + "]", e);
        }
    }

    public String previewModConfig(String mod, String type, String path, JsonElement value) {
        try {
            JsonObject desc = forge.describe(mod, type, path);
            if (desc.has("sensitive") && desc.get("sensitive").getAsBoolean()) {
                return "Invalid config.write: sensitive config key cannot be written";
            }
            JsonElement old = desc.get("value");
            return "config.write " + mod + "|" + type + "|" + path + ": " + old + " -> " + value
                    + " (mod-dependent)";
        } catch (Exception e) {
            return "Invalid config.write: " + safeMessage(e);
        }
    }

    public JsonObject setModConfig(String mod, String type, String path, JsonElement value) throws Exception {
        JsonObject desc = forge.describe(mod, type, path);
        if (desc.has("sensitive") && desc.get("sensitive").getAsBoolean()) {
            throw new IllegalArgumentException("Sensitive config keys cannot be written");
        }
        JsonObject rawDesc = forge.describeRaw(mod, type, path);
        JsonElement oldRaw = rawDesc.has("value") ? rawDesc.get("value") : desc.get("value");
        JsonElement old = desc.get("value");
        Path file = forge.fileOf(mod, type);
        Path toCopy = file != null && Files.isRegularFile(file) ? file : null;
        String copyName = file != null && file.getFileName() != null ? file.getFileName().toString() : "config";
        String keyRef = mod + "|" + type + "|" + path;
        BackupStore.BackupRef backup = backups.create("modconfig",
                Map.of("mod", mod == null ? "" : mod, "type", type == null ? "" : type,
                        "path", path == null ? "" : path),
                List.of(new SettingChange("modconfig", keyRef, oldRaw, value, "mod-dependent")), toCopy, copyName);
        try {
            JsonObject result = forge.setValue(mod, type, path, value);
            JsonObject out = new JsonObject();
            out.addProperty("mod", mod);
            out.addProperty("type", type);
            out.addProperty("path", path);
            out.add("oldValue", old);
            out.add("newValue", result != null && result.has("newValue") ? result.get("newValue") : value);
            out.addProperty("apply", "mod-dependent");
            out.addProperty("restartHint", true);
            out.addProperty("backupId", backup.id());
            return out;
        } catch (Exception e) {
            String rollbackNote = "";
            try {
                forge.restoreValue(mod, type, path, oldRaw);
                rollbackNote = " (auto-rollback attempted)";
            } catch (Exception rollbackError) {
                rollbackNote = " (auto-rollback failed: " + safeMessage(rollbackError) + ")";
            }
            throw new IllegalStateException(safeMessage(e) + rollbackNote + " [backup " + backup.id() + "]", e);
        }
    }

    public JsonObject writeRaw(String file, String content) throws Exception {
        return raw.write(file, content);
    }

    public String previewRollback(String backupIdOrNull) {
        String id = backupIdOrNull == null || backupIdOrNull.isBlank() ? null : backupIdOrNull.trim();
        try {
            BackupStore.BackupRef ref = id == null
                    ? backups.latest(null).orElse(null)
                    : backups.find(id).orElse(null);
            String prefix = id == null ? "Restore latest backup" : "Restore backup " + id;
            if (ref == null) {
                return id == null ? prefix : prefix + " (not found)";
            }
            String kind = BackupStore.stringField(ref.manifest(), "kind");
            List<String> parts = new ArrayList<>();
            if ("raw".equals(kind)) {
                JsonObject meta = ref.manifest().has("metadata") && ref.manifest().get("metadata").isJsonObject()
                        ? ref.manifest().getAsJsonObject("metadata") : new JsonObject();
                String file = stringField(meta, "file");
                parts.add("raw file " + (file == null ? "(unknown)" : file) + " -> saved content");
            } else if ("options".equals(kind) || "modconfig".equals(kind)) {
                JsonArray changes = ref.manifest().has("changes") && ref.manifest().get("changes").isJsonArray()
                        ? ref.manifest().getAsJsonArray("changes") : new JsonArray();
                for (JsonElement element : changes) {
                    if (element == null || !element.isJsonObject()) {
                        continue;
                    }
                    JsonObject item = element.getAsJsonObject();
                    String key = stringField(item, "key");
                    String before = item.has("newValue") ? String.valueOf(item.get("newValue")) : "?";
                    String after = item.has("oldValue") ? String.valueOf(item.get("oldValue")) : "?";
                    parts.add((key == null ? "?" : key) + ": " + before + " -> " + after);
                    if (parts.size() >= 5) {
                        break;
                    }
                }
            }
            if (parts.isEmpty()) {
                parts.add(kind == null || kind.isBlank() ? "saved state" : kind);
            }
            String text = prefix + ": " + String.join("; ", parts) + " [" + ref.id() + "]";
            return text.length() > 480 ? text.substring(0, 480) + "..." : text;
        } catch (RuntimeException e) {
            return id == null ? "Restore latest backup" : "Restore backup " + id;
        }
    }

    public JsonObject rollback(String backupIdOrNull) throws Exception {
        BackupStore.BackupRef ref;
        if (backupIdOrNull == null || backupIdOrNull.isBlank()) {
            ref = backups.latest(null).orElseThrow(() -> new IllegalArgumentException("No backups available"));
        } else {
            ref = backups.find(backupIdOrNull).orElseThrow(
                    () -> new IllegalArgumentException("Backup not found: " + backupIdOrNull));
        }
        String kind = BackupStore.stringField(ref.manifest(), "kind");
        JsonArray changes = ref.manifest().has("changes") && ref.manifest().get("changes").isJsonArray()
                ? ref.manifest().getAsJsonArray("changes") : new JsonArray();
        List<String> restoredKeys = new ArrayList<>();
        int restored = 0;
        if ("raw".equals(kind)) {
            JsonObject rawResult = raw.restore(ref);
            restoredKeys.add(rawResult.has("file") ? rawResult.get("file").getAsString() : "");
            restored = 1;
        } else if ("options".equals(kind)) {
            List<JsonObject> items = new ArrayList<>();
            for (JsonElement element : changes) {
                if (element != null && element.isJsonObject()) {
                    items.add(element.getAsJsonObject());
                }
            }
            for (int i = items.size() - 1; i >= 0; i--) {
                JsonObject item = items.get(i);
                String key = stringField(item, "key");
                JsonElement oldValue = item.has("oldValue") ? item.get("oldValue") : JsonNull.INSTANCE;
                options.apply(key, oldValue);
                restoredKeys.add(key);
                restored++;
            }
        } else if ("modconfig".equals(kind)) {
            JsonObject metadata = ref.manifest().has("metadata") && ref.manifest().get("metadata").isJsonObject()
                    ? ref.manifest().getAsJsonObject("metadata") : new JsonObject();
            for (JsonElement element : changes) {
                if (element == null || !element.isJsonObject()) {
                    continue;
                }
                JsonObject item = element.getAsJsonObject();
                String key = stringField(item, "key");
                String mod = stringField(metadata, "mod");
                String type = stringField(metadata, "type");
                String path = stringField(metadata, "path");
                if (mod == null || type == null || path == null) {
                    String[] parts = key == null ? new String[0] : key.split("\\|", 3);
                    if (parts.length != 3) {
                        throw new IllegalArgumentException("Invalid modconfig backup key: " + key);
                    }
                    mod = parts[0];
                    type = parts[1];
                    path = parts[2];
                }
                JsonElement oldValue = item.has("oldValue") ? item.get("oldValue") : JsonNull.INSTANCE;
                forge.restoreValue(mod, type, path, oldValue);
                restoredKeys.add(key);
                restored++;
            }
        } else {
            throw new IllegalArgumentException("Unknown backup kind: " + kind);
        }
        JsonObject out = new JsonObject();
        out.addProperty("backupId", ref.id());
        out.addProperty("kind", kind);
        out.addProperty("restored", restored);
        JsonArray keys = new JsonArray();
        for (String key : restoredKeys) {
            keys.add(key);
        }
        out.add("changes", keys);
        return out;
    }

    private OptionSpec specFor(String key) throws Exception {
        JsonArray catalog = options.catalog();
        if (catalog != null) {
            for (JsonElement element : catalog) {
                if (element == null || !element.isJsonObject()) {
                    continue;
                }
                JsonObject entry = element.getAsJsonObject();
                if (!entry.has("key") || !key.equals(entry.get("key").getAsString())) {
                    continue;
                }
                String category = stringField(entry, "category");
                String typeName = stringField(entry, "type");
                OptionSpec.OptionType type = OptionSpec.OptionType.valueOf(typeName);
                List<String> values = new ArrayList<>();
                if (entry.has("values") && entry.get("values").isJsonArray()) {
                    for (JsonElement v : entry.getAsJsonArray("values")) {
                        values.add(v.getAsString());
                    }
                }
                Double min = entry.has("min") && !entry.get("min").isJsonNull() ? entry.get("min").getAsDouble() : null;
                Double max = entry.has("max") && !entry.get("max").isJsonNull() ? entry.get("max").getAsDouble() : null;
                return new OptionSpec(key, category == null ? "" : category, type, values, min, max,
                        stringField(entry, "apply"), stringField(entry, "description"));
            }
        }
        throw new IllegalArgumentException("Unknown option: " + key);
    }

    private static String stringField(JsonObject object, String field) {
        if (object == null || !object.has(field) || object.get(field).isJsonNull()) {
            return null;
        }
        JsonElement element = object.get(field);
        return element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static String safeMessage(Throwable t) {
        String message = t.getMessage();
        return message == null || message.isBlank() ? t.getClass().getSimpleName() : message;
    }
}
