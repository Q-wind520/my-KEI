package top.qwind.mykei.tool.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsManagerTest {
    private static final class FakeOptions implements OptionsAccess {
        final Map<String, JsonElement> values = new LinkedHashMap<>();
        final List<JsonElement> applied = new ArrayList<>();
        final Path file;
        boolean failNextForValue;

        FakeOptions(Path file) {
            this.file = file;
            values.put("renderDistance", new JsonPrimitive(12));
            values.put("gamma", new JsonPrimitive(0.5));
        }

        @Override public JsonObject snapshot() {
            JsonObject out = new JsonObject();
            values.forEach(out::add);
            return out;
        }

        @Override public JsonArray catalog() {
            JsonArray out = new JsonArray();
            out.add(entry("renderDistance", "INT", 2.0, 32.0, null, "live"));
            out.add(entry("gamma", "DOUBLE", 0.0, 1.0, null, "live"));
            return out;
        }

        private static JsonObject entry(String key, String type, Double min, Double max, List<String> values, String apply) {
            JsonObject e = new JsonObject();
            e.addProperty("key", key);
            e.addProperty("category", "video");
            e.addProperty("type", type);
            if (min != null) e.addProperty("min", min);
            if (max != null) e.addProperty("max", max);
            e.addProperty("apply", apply);
            e.addProperty("description", key);
            return e;
        }

        @Override public OptionChange apply(String key, JsonElement value) throws Exception {
            applied.add(value);
            JsonElement old = values.get(key);
            if (old == null) {
                throw new IllegalArgumentException("Unknown option: " + key);
            }
            if (failNextForValue && value.getAsInt() == 16) {
                throw new IllegalStateException("boom");
            }
            values.put(key, value);
            return new OptionChange(old, value, "live");
        }

        @Override public Path optionsFile() {
            return file;
        }
    }

    private static class FakeForge implements ForgeConfigAccess {
        final Map<String, JsonElement> values = new LinkedHashMap<>();
        final Path file;
        boolean failNext;

        FakeForge(Path file) {
            this.file = file;
            values.put("m|client|test.key", new JsonPrimitive("old"));
        }

        @Override public JsonArray list() {
            return new JsonArray();
        }

        @Override public JsonObject describe(String mod, String type, String path) {
            JsonObject out = new JsonObject();
            out.addProperty("mod", mod);
            out.addProperty("type", type);
            out.addProperty("path", path);
            JsonElement value = values.get(mod + "|" + type + "|" + path);
            if (value == null) {
                throw new IllegalArgumentException("Unknown config key");
            }
            out.add("value", value);
            out.addProperty("sensitive", false);
            return out;
        }

        @Override public JsonObject setValue(String mod, String type, String path, JsonElement value) throws Exception {
            String key = mod + "|" + type + "|" + path;
            JsonElement old = values.get(key);
            if (old == null) throw new IllegalArgumentException("Unknown config key");
            if (failNext) {
                failNext = false;
                throw new IllegalStateException("forge boom");
            }
            values.put(key, value);
            JsonObject out = new JsonObject();
            out.add("oldValue", old);
            out.add("newValue", value);
            out.addProperty("apply", "mod-dependent");
            return out;
        }

        @Override public JsonObject restoreValue(String mod, String type, String path, JsonElement oldValue) {
            values.put(mod + "|" + type + "|" + path, oldValue);
            JsonObject out = new JsonObject();
            out.addProperty("restored", true);
            return out;
        }

        @Override public Path fileOf(String mod, String type) {
            return file;
        }
    }

    private static SettingsManager manager(Path dir, FakeOptions options, FakeForge forge, BackupStore backups,
                                           RawConfigService raw) {
        return new SettingsManager(options, forge, raw, backups);
    }

    @Test
    void setOptionBacksUpAppliesAndRollsBack(@TempDir Path dir) throws Exception {
        Path optionsFile = Files.writeString(dir.resolve("options.txt"), "renderDistance:12\n");
        FakeOptions options = new FakeOptions(optionsFile);
        FakeForge forge = new FakeForge(Files.writeString(dir.resolve("forge.toml"), "a = 1\n"));
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService raw = new RawConfigService(Files.createDirectories(dir.resolve("config")), backups, 2000);
        SettingsManager manager = manager(dir, options, forge, backups, raw);

        JsonObject result = manager.setOption("renderDistance", new JsonPrimitive(16));
        assertEquals(12, result.get("oldValue").getAsInt());
        assertEquals(16, result.get("newValue").getAsInt());
        assertEquals("live", result.get("apply").getAsString());
        String backupId = result.get("backupId").getAsString();
        assertEquals(16, options.values.get("renderDistance").getAsInt());
        assertTrue(backups.find(backupId).isPresent());
        assertEquals("renderDistance:12\n", Files.readString(backups.find(backupId).orElseThrow().directory().resolve("options.txt")));

        JsonObject rolledBack = manager.rollback(backupId);
        assertEquals(backupId, rolledBack.get("backupId").getAsString());
        assertEquals(12, options.values.get("renderDistance").getAsInt());
        assertEquals(1, rolledBack.get("restored").getAsInt());
        assertEquals("options", rolledBack.get("kind").getAsString());
    }

    @Test
    void setOptionAutoRollsBackOnApplyFailure(@TempDir Path dir) throws Exception {
        Path optionsFile = Files.writeString(dir.resolve("options.txt"), "renderDistance:12\n");
        FakeOptions options = new FakeOptions(optionsFile);
        options.failNextForValue = true;
        FakeForge forge = new FakeForge(Files.writeString(dir.resolve("forge.toml"), "a = 1\n"));
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService raw = new RawConfigService(Files.createDirectories(dir.resolve("config")), backups, 2000);
        SettingsManager manager = manager(dir, options, forge, backups, raw);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> manager.setOption("renderDistance", new JsonPrimitive(16)));
        assertTrue(error.getMessage().contains("boom"));
        assertEquals(12, options.values.get("renderDistance").getAsInt());
        assertEquals(2, options.applied.size());
        assertEquals(12, options.applied.get(1).getAsInt());
        assertEquals(1, backups.list().size());
    }

    @Test
    void previewSetValidatesAndFormatsOldToNew(@TempDir Path dir) throws Exception {
        Path optionsFile = Files.writeString(dir.resolve("options.txt"), "x");
        FakeOptions options = new FakeOptions(optionsFile);
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService raw = new RawConfigService(Files.createDirectories(dir.resolve("config")), backups, 2000);
        FakeForge forge = new FakeForge(Files.writeString(dir.resolve("forge.toml"), "a = 1\n"));
        SettingsManager manager = manager(dir, options, forge, backups, raw);
        String preview = manager.previewSet("renderDistance", new JsonPrimitive(20));
        assertTrue(preview.contains("renderDistance"));
        assertTrue(preview.contains("12"));
        assertTrue(preview.contains("20"));
        assertTrue(preview.contains("live"));
        assertTrue(manager.previewSet("renderDistance", new JsonPrimitive(99)).startsWith("Invalid"));
        assertTrue(manager.previewSet("missing", new JsonPrimitive(2)).startsWith("Invalid"));
    }

    @Test
    void modConfigSetBacksUpAutoRollsBackAndRestores(@TempDir Path dir) throws Exception {
        Path optionsFile = Files.writeString(dir.resolve("options.txt"), "x");
        FakeOptions options = new FakeOptions(optionsFile);
        Path forgeFile = Files.writeString(dir.resolve("forge.toml"), "key = \"old\"\n");
        FakeForge forge = new FakeForge(forgeFile);
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService raw = new RawConfigService(Files.createDirectories(dir.resolve("config")), backups, 2000);
        SettingsManager manager = manager(dir, options, forge, backups, raw);

        JsonObject result = manager.setModConfig("m", "client", "test.key", new JsonPrimitive("new"));
        assertEquals("old", result.get("oldValue").getAsString());
        assertEquals("new", result.get("newValue").getAsString());
        assertEquals("mod-dependent", result.get("apply").getAsString());
        assertTrue(result.get("restartHint").getAsBoolean());
        String backupId = result.get("backupId").getAsString();
        assertEquals("key = \"old\"\n", Files.readString(backups.find(backupId).orElseThrow().directory().resolve("forge.toml")));

        forge.failNext = true;
        assertThrows(IllegalStateException.class,
                () -> manager.setModConfig("m", "client", "test.key", new JsonPrimitive("broken")));
        assertEquals("new", forge.values.get("m|client|test.key").getAsString());

        JsonObject rollback = manager.rollback(backupId);
        assertEquals("modconfig", rollback.get("kind").getAsString());
        assertEquals("old", forge.values.get("m|client|test.key").getAsString());
        assertTrue(manager.previewModConfig("m", "client", "test.key", new JsonPrimitive("v")).contains("old"));
    }

    @Test
    void rawWriteDelegatesAndRollbackUsesLatestWhenIdBlank(@TempDir Path dir) throws Exception {
        Path optionsFile = Files.writeString(dir.resolve("options.txt"), "x");
        FakeOptions options = new FakeOptions(optionsFile);
        FakeForge forge = new FakeForge(Files.writeString(dir.resolve("forge.toml"), "a = 1\n"));
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        Path configDir = Files.createDirectories(dir.resolve("config"));
        Files.writeString(configDir.resolve("a.json"), "{\"a\":1}");
        RawConfigService raw = new RawConfigService(configDir, backups, 2000);
        SettingsManager manager = manager(dir, options, forge, backups, raw);

        JsonObject written = manager.writeRaw("a.json", "{\"a\":2}");
        String backupId = written.get("backupId").getAsString();
        JsonObject rollback = manager.rollback(null);
        assertEquals(backupId, rollback.get("backupId").getAsString());
        assertEquals("raw", rollback.get("kind").getAsString());
        assertEquals("{\"a\":1}", Files.readString(configDir.resolve("a.json")));

        BackupStore empty = new BackupStore(dir.resolve("empty-backups"));
        SettingsManager noBackups = manager(dir, options, forge, empty,
                new RawConfigService(configDir, empty, 2000));
        assertThrows(IllegalArgumentException.class, () -> noBackups.rollback(null));
        assertThrows(IllegalArgumentException.class, () -> noBackups.rollback("missing"));
    }

    @Test
    void setOptionReportsKeybindConflicts(@TempDir Path dir) throws Exception {
        Path optionsFile = Files.writeString(dir.resolve("options.txt"), "renderDistance:12\n");
        Map<String, JsonElement> values = new LinkedHashMap<>();
        values.put("key.forward", new JsonPrimitive("key.keyboard.w"));
        values.put("key.jump", new JsonPrimitive("key.keyboard.space"));
        OptionsAccess options = new OptionsAccess() {
            @Override public JsonObject snapshot() {
                JsonObject out = new JsonObject();
                values.forEach(out::add);
                return out;
            }
            @Override public JsonArray catalog() {
                JsonArray out = new JsonArray();
                JsonObject entry = new JsonObject();
                entry.addProperty("key", "key.jump");
                entry.addProperty("category", "controls");
                entry.addProperty("type", "KEYBIND");
                entry.addProperty("apply", "live");
                entry.addProperty("description", "Jump");
                out.add(entry);
                return out;
            }
            @Override public OptionChange apply(String key, JsonElement value) {
                JsonElement old = values.get(key);
                values.put(key, value);
                return new OptionChange(old, value, "live");
            }
            @Override public Path optionsFile() { return optionsFile; }
            @Override public List<String> keybindConflicts(String key, JsonElement value) {
                return "key.jump".equals(key) ? List.of("key.forward", "key.jump") : List.of();
            }
        };
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        SettingsManager manager = new SettingsManager(options, new FakeForgeWithoutFile(dir), new RawConfigService(
                Files.createDirectories(dir.resolve("config")), backups, 2000), backups);
        JsonObject out = manager.setOption("key.jump", new JsonPrimitive("key.keyboard.space"));
        assertTrue(out.has("conflicts"));
        assertEquals(2, out.getAsJsonArray("conflicts").size());
        assertTrue(out.get("conflictWarning").getAsString().contains("key.forward"));
    }

    private static final class FakeForgeWithoutFile extends FakeForge {
        FakeForgeWithoutFile(Path dir) { super(dir.resolve("forge.toml")); }
    }

    @Test
    void modConfigRollbackRestoresRawValueEvenWhenDescribeRedactsPattern(@TempDir Path dir) throws Exception {
        Path optionsFile = Files.writeString(dir.resolve("options.txt"), "x");
        FakeOptions options = new FakeOptions(optionsFile);
        Map<String, JsonElement> values = new LinkedHashMap<>();
        values.put("m|client|note", new JsonPrimitive("Bearer abcdef123456"));
        ForgeConfigAccess forge = new ForgeConfigAccess() {
            boolean fail;
            @Override public JsonArray list() { return new JsonArray(); }
            @Override public JsonObject describe(String mod, String type, String path) {
                JsonObject out = new JsonObject();
                out.addProperty("mod", mod);
                out.addProperty("type", type);
                out.addProperty("path", path);
                out.add("value", new JsonPrimitive("Bearer ***"));
                out.addProperty("sensitive", false);
                return out;
            }
            @Override public JsonObject describeRaw(String mod, String type, String path) {
                JsonObject out = describe(mod, type, path);
                out.add("value", values.get(mod + "|" + type + "|" + path));
                return out;
            }
            @Override public JsonObject setValue(String mod, String type, String path, JsonElement value) {
                String key = mod + "|" + type + "|" + path;
                JsonElement old = values.get(key);
                if (fail) {
                    fail = false;
                    throw new IllegalStateException("boom");
                }
                values.put(key, value);
                JsonObject out = new JsonObject();
                out.add("oldValue", old);
                out.add("newValue", value);
                return out;
            }
            @Override public JsonObject restoreValue(String mod, String type, String path, JsonElement oldValue) {
                values.put(mod + "|" + type + "|" + path, oldValue);
                return new JsonObject();
            }
            @Override public java.nio.file.Path fileOf(String mod, String type) { return null; }
        };
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        RawConfigService raw = new RawConfigService(Files.createDirectories(dir.resolve("config")), backups, 2000);
        SettingsManager manager = new SettingsManager(options, forge, raw, backups);
        JsonObject ok = manager.setModConfig("m", "client", "note", new JsonPrimitive("new"));
        assertEquals("Bearer ***", ok.get("oldValue").getAsString());
        JsonObject second = manager.setModConfig("m", "client", "note", new JsonPrimitive("newer"));
        assertNotNull(second);
        assertEquals("newer", values.get("m|client|note").getAsString());
        String backupId = ok.get("backupId").getAsString();
        manager.rollback(backupId);
        assertEquals("Bearer abcdef123456", values.get("m|client|note").getAsString());
    }
}
