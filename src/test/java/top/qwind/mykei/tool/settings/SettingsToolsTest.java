package top.qwind.mykei.tool.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class SettingsToolsTest {
    private static final class FakeOptions implements OptionsAccess {
        final Map<String, JsonElement> values = new LinkedHashMap<>();
        final Path file;

        FakeOptions(Path file) {
            this.file = file;
            values.put("renderDistance", new JsonPrimitive(12));
        }

        @Override public JsonObject snapshot() {
            JsonObject o = new JsonObject();
            values.forEach(o::add);
            return o;
        }

        @Override public JsonArray catalog() {
            JsonObject e = new JsonObject();
            e.addProperty("key", "renderDistance");
            e.addProperty("category", "video");
            e.addProperty("type", "INT");
            e.addProperty("min", 2.0);
            e.addProperty("max", 32.0);
            e.addProperty("apply", "live");
            e.addProperty("description", "render distance");
            JsonArray a = new JsonArray();
            a.add(e);
            return a;
        }

        @Override public OptionChange apply(String key, JsonElement value) {
            JsonElement old = values.get(key);
            if (old == null) throw new IllegalArgumentException("Unknown option: " + key);
            values.put(key, value);
            return new OptionChange(old, value, "live");
        }

        @Override public Path optionsFile() { return file; }
    }

    private static final class FakeForge implements ForgeConfigAccess {
        final Map<String, JsonElement> values = new LinkedHashMap<>();
        final Path file;
        boolean sensitive;

        FakeForge(Path file) {
            this.file = file;
            values.put("m|client|test.key", new JsonPrimitive("old"));
        }

        @Override public JsonArray list() {
            JsonObject cfg = new JsonObject();
            cfg.addProperty("mod", "m");
            cfg.addProperty("type", "client");
            cfg.addProperty("file", "m-client.toml");
            JsonArray entries = new JsonArray();
            JsonObject entry = new JsonObject();
            entry.addProperty("path", "test.key");
            entry.add("value", values.get("m|client|test.key"));
            entry.addProperty("sensitive", sensitive);
            entries.add(entry);
            cfg.add("entries", entries);
            JsonObject other = new JsonObject();
            other.addProperty("mod", "other");
            other.addProperty("type", "common");
            other.addProperty("file", "other-common.toml");
            other.add("entries", new JsonArray());
            JsonArray out = new JsonArray();
            out.add(cfg);
            out.add(other);
            return out;
        }

        @Override public JsonObject describe(String mod, String type, String path) {
            JsonObject out = new JsonObject();
            out.addProperty("mod", mod);
            out.addProperty("type", type);
            out.addProperty("path", path);
            JsonElement v = values.get(mod + "|" + type + "|" + path);
            if (v == null) throw new IllegalArgumentException("Unknown config key");
            out.add("value", v);
            out.addProperty("sensitive", sensitive);
            return out;
        }

        @Override public JsonObject setValue(String mod, String type, String path, JsonElement value) {
            String key = mod + "|" + type + "|" + path;
            JsonElement old = values.get(key);
            values.put(key, value);
            JsonObject out = new JsonObject();
            out.add("oldValue", old);
            out.add("newValue", value);
            out.addProperty("apply", "mod-dependent");
            return out;
        }

        @Override public JsonObject restoreValue(String mod, String type, String path, JsonElement oldValue) {
            values.put(mod + "|" + type + "|" + path, oldValue);
            return new JsonObject();
        }

        @Override public Path fileOf(String mod, String type) { return file; }
    }

    private static final class Fixture {
        SettingsManager manager;
        RawConfigService raw;
        FakeOptions options;
        FakeForge forge;
        Path configDir;
    }

    private static Fixture fixture(Path dir) throws Exception {
        Fixture f = new Fixture();
        f.options = new FakeOptions(Files.writeString(dir.resolve("options.txt"), "renderDistance:12\n"));
        f.forge = new FakeForge(Files.writeString(dir.resolve("forge.toml"), "key = \"old\"\n"));
        BackupStore backups = new BackupStore(dir.resolve("backups"));
        f.configDir = Files.createDirectories(dir.resolve("config"));
        f.raw = new RawConfigService(f.configDir, backups, 2000);
        f.manager = new SettingsManager(f.options, f.forge, f.raw, backups);
        return f;
    }

    private static int count(JsonElement... ignored) { return 0; }

    @Test
    void settingsSetToolMetadataPreviewExecuteAndErrors(@TempDir Path dir) throws Exception {
        Fixture f = fixture(dir);
        SettingsSetTool tool = new SettingsSetTool(f.manager);
        assertEquals("settings.set", tool.name());
        assertEquals(PermissionLevel.OPERATOR, tool.permission());
        assertTrue(tool.requiresConfirmation());
        assertTrue(tool.mutating());
        JsonObject args = new JsonObject();
        args.addProperty("key", "renderDistance");
        args.add("value", new JsonPrimitive(20));
        String preview = tool.preview(args);
        assertTrue(preview.contains("renderDistance"));
        assertTrue(preview.contains("12"));
        assertTrue(preview.contains("20"));
        assertTrue(preview.contains("live"));
        ToolResult result = tool.execute(args, ToolContext.none());
        assertTrue(result.ok());
        assertEquals(20, result.data().getAsJsonObject().get("newValue").getAsInt());
        assertTrue(result.data().getAsJsonObject().has("backupId"));
        assertEquals(20, f.options.values.get("renderDistance").getAsInt());

        JsonObject missing = new JsonObject();
        missing.addProperty("key", "renderDistance");
        assertFalse(tool.execute(missing, ToolContext.none()).ok());
        JsonObject invalid = new JsonObject();
        invalid.addProperty("key", "renderDistance");
        invalid.add("value", new JsonPrimitive(99));
        assertFalse(tool.execute(invalid, ToolContext.none()).ok());
        assertFalse(tool.execute(args, new ToolContext(() -> true, new ActionController())).ok());
    }

    @Test
    void settingsRollbackToolPreviewAndExecute(@TempDir Path dir) throws Exception {
        Fixture f = fixture(dir);
        SettingsSetTool set = new SettingsSetTool(f.manager);
        JsonObject setArgs = new JsonObject();
        setArgs.addProperty("key", "renderDistance");
        setArgs.add("value", new JsonPrimitive(20));
        ToolResult setResult = set.execute(setArgs, ToolContext.none());
        String backupId = setResult.data().getAsJsonObject().get("backupId").getAsString();

        SettingsRollbackTool tool = new SettingsRollbackTool(f.manager);
        assertEquals("settings.rollback", tool.name());
        assertEquals(PermissionLevel.OPERATOR, tool.permission());
        assertTrue(tool.requiresConfirmation());
        String latestPreview = tool.preview(new JsonObject());
        assertTrue(latestPreview.startsWith("Restore latest backup"), latestPreview);
        assertTrue(latestPreview.contains("renderDistance"), latestPreview);
        JsonObject args = new JsonObject();
        args.addProperty("backupId", backupId);
        String idPreview = tool.preview(args);
        assertTrue(idPreview.contains(backupId));
        assertTrue(idPreview.contains("renderDistance"));
        assertTrue(tool.execute(args, ToolContext.none()).ok());
        assertEquals(12, f.options.values.get("renderDistance").getAsInt());
        JsonObject missing = new JsonObject();
        missing.addProperty("backupId", "nope");
        assertFalse(tool.execute(missing, ToolContext.none()).ok());
    }

    @Test
    void configListToolFiltersAndObserves(@TempDir Path dir) throws Exception {
        Fixture f = fixture(dir);
        ConfigListTool tool = new ConfigListTool(f.forge);
        assertEquals("config.list", tool.name());
        assertEquals(PermissionLevel.OBSERVE, tool.permission());
        assertFalse(tool.requiresConfirmation());
        ToolResult all = tool.execute(new JsonObject(), ToolContext.none());
        assertTrue(all.ok());
        JsonObject allData = all.data().getAsJsonObject();
        assertEquals(2, allData.get("total").getAsInt());
        assertEquals(2, allData.getAsJsonArray("configs").size());
        JsonObject filter = new JsonObject();
        filter.addProperty("mod", "m");
        ToolResult filtered = tool.execute(filter, ToolContext.none());
        assertTrue(filtered.ok());
        JsonObject filteredData = filtered.data().getAsJsonObject();
        assertEquals(1, filteredData.getAsJsonArray("configs").size());
        assertEquals("m", filteredData.getAsJsonArray("configs").get(0).getAsJsonObject().get("mod").getAsString());
        JsonObject typeFilter = new JsonObject();
        typeFilter.addProperty("type", "common");
        assertEquals(1, tool.execute(typeFilter, ToolContext.none()).data().getAsJsonObject()
                .getAsJsonArray("configs").size());
    }

    @Test
    void configWriteToolForgeModePreviewExecuteSensitiveAndValidation(@TempDir Path dir) throws Exception {
        Fixture f = fixture(dir);
        ConfigWriteTool tool = new ConfigWriteTool(f.manager, f.raw);
        assertEquals("config.write", tool.name());
        assertEquals(PermissionLevel.OPERATOR, tool.permission());
        assertTrue(tool.requiresConfirmation());
        JsonObject args = new JsonObject();
        args.addProperty("mode", "forge");
        args.addProperty("mod", "m");
        args.addProperty("type", "client");
        args.addProperty("path", "test.key");
        args.addProperty("value", "new");
        String preview = tool.preview(args);
        assertTrue(preview.contains("old"));
        assertTrue(preview.contains("new"));
        ToolResult ok = tool.execute(args, ToolContext.none());
        assertTrue(ok.ok());
        assertEquals("new", ok.data().getAsJsonObject().get("newValue").getAsString());
        assertEquals("new", f.forge.values.get("m|client|test.key").getAsString());

        JsonObject missing = new JsonObject();
        missing.addProperty("mode", "forge");
        missing.addProperty("mod", "m");
        assertFalse(tool.execute(missing, ToolContext.none()).ok());
        f.forge.sensitive = true;
        assertTrue(tool.preview(args).toLowerCase().contains("sensitive"));
        assertFalse(tool.execute(args, ToolContext.none()).ok());
        f.forge.sensitive = false;
        JsonObject unknown = new JsonObject();
        unknown.addProperty("mode", "weird");
        assertFalse(tool.execute(unknown, ToolContext.none()).ok());
        assertFalse(tool.execute(args, new ToolContext(() -> true, new ActionController())).ok());
    }

    @Test
    void configWriteToolRawModePreviewExecuteAndRejections(@TempDir Path dir) throws Exception {
        Fixture f = fixture(dir);
        Files.writeString(f.configDir.resolve("a.json"), "{\"a\":1}");
        ConfigWriteTool tool = new ConfigWriteTool(f.manager, f.raw);
        JsonObject args = new JsonObject();
        args.addProperty("mode", "raw");
        args.addProperty("file", "a.json");
        args.addProperty("content", "{\"a\":2}");
        String preview = tool.preview(args);
        assertTrue(preview.contains("- "));
        assertTrue(preview.contains("+ "));
        ToolResult ok = tool.execute(args, ToolContext.none());
        assertTrue(ok.ok());
        assertTrue(Files.readString(f.configDir.resolve("a.json")).contains("2"));
        assertTrue(ok.data().getAsJsonObject().get("restartHint").getAsBoolean());

        JsonObject traversal = new JsonObject();
        traversal.addProperty("mode", "raw");
        traversal.addProperty("file", "../evil.json");
        traversal.addProperty("content", "{}");
        assertFalse(tool.execute(traversal, ToolContext.none()).ok());
        assertTrue(tool.preview(traversal).startsWith("Invalid config write:"));

        JsonObject sensitive = new JsonObject();
        sensitive.addProperty("mode", "raw");
        sensitive.addProperty("file", "b.toml");
        sensitive.addProperty("content", "apiKey = \"sk-x\"\n");
        assertFalse(tool.execute(sensitive, ToolContext.none()).ok());
    }

    @Test
    void configListPagesResultsAndKeepsValidJson() throws Exception {
        JsonArray many = new JsonArray();
        for (int i = 0; i < 25; i++) {
            JsonObject cfg = new JsonObject();
            cfg.addProperty("mod", "mod" + i);
            cfg.addProperty("type", "client");
            cfg.addProperty("file", "mod" + i + "-client.toml");
            JsonArray entries = new JsonArray();
            for (int j = 0; j < 80; j++) {
                JsonObject e = new JsonObject();
                e.addProperty("path", "some.really.long.configuration.path.number." + j);
                e.addProperty("value", "some-long-config-value-" + j);
                e.addProperty("sensitive", false);
                entries.add(e);
            }
            cfg.add("entries", entries);
            many.add(cfg);
        }
        ForgeConfigAccess big = new ForgeConfigAccess() {
            @Override public JsonArray list() { return many; }
            @Override public JsonObject describe(String mod, String type, String path) { return new JsonObject(); }
            @Override public JsonObject setValue(String mod, String type, String path, JsonElement value) { return new JsonObject(); }
            @Override public JsonObject restoreValue(String mod, String type, String path, JsonElement oldValue) { return new JsonObject(); }
            @Override public java.nio.file.Path fileOf(String mod, String type) { return null; }
        };
        ConfigListTool tool = new ConfigListTool(big);
        ToolResult result = tool.execute(new JsonObject(), ToolContext.none());
        assertTrue(result.ok());
        String json = result.toJson();
        assertTrue(json.length() <= 8000, "config.list output should stay usable under default limits: " + json.length());
        JsonObject data = result.data().getAsJsonObject();
        assertEquals(25, data.get("total").getAsInt());
        assertTrue(data.getAsJsonArray("configs").size() <= 10);
        assertTrue(data.has("nextOffset"));
        JsonObject nextPageArgs = new JsonObject();
        nextPageArgs.addProperty("offset", data.get("nextOffset").getAsInt());
        JsonObject secondPage = tool.execute(nextPageArgs, ToolContext.none()).data().getAsJsonObject();
        assertTrue(secondPage.getAsJsonArray("configs").size() >= 1);
        JsonObject filteredArgs = new JsonObject();
        filteredArgs.addProperty("mod", "mod24");
        JsonObject second = tool.execute(filteredArgs, ToolContext.none()).data().getAsJsonObject();
        assertEquals(1, second.get("total").getAsInt());
        assertEquals(1, second.getAsJsonArray("configs").size());
    }

    @Test
    void configListHonorsRuntimeLimitAndEntryOffset(@TempDir Path dir) throws Exception {
        Fixture f = fixture(dir);
        JsonArray many = new JsonArray();
        JsonObject cfg = new JsonObject();
        cfg.addProperty("mod", "big");
        cfg.addProperty("type", "client");
        cfg.addProperty("file", "big-client.toml");
        JsonArray entries = new JsonArray();
        for (int j = 0; j < 80; j++) {
            JsonObject e = new JsonObject();
            e.addProperty("path", "some.really.long.configuration.path.number." + j);
            e.addProperty("value", "some-long-config-value-" + j);
            e.addProperty("sensitive", false);
            entries.add(e);
        }
        cfg.add("entries", entries);
        many.add(cfg);
        ForgeConfigAccess big = new ForgeConfigAccess() {
            @Override public JsonArray list() { return many; }
            @Override public JsonObject describe(String mod, String type, String path) { return new JsonObject(); }
            @Override public JsonObject setValue(String mod, String type, String path, JsonElement value) { return new JsonObject(); }
            @Override public JsonObject restoreValue(String mod, String type, String path, JsonElement oldValue) { return new JsonObject(); }
            @Override public java.nio.file.Path fileOf(String mod, String type) { return null; }
        };
        ConfigListTool tool = new ConfigListTool(big);
        ToolResult result = tool.execute(new JsonObject(),
                new ToolContext(() -> false, new ActionController(), 1200));
        assertTrue(result.ok(), result.error());
        assertTrue(result.toJson().length() <= 1200, "length=" + result.toJson().length());
        JsonObject data = JsonParser.parseString(result.toJson()).getAsJsonObject().getAsJsonObject("data");
        JsonObject config = data.getAsJsonArray("configs").get(0).getAsJsonObject();
        assertTrue(config.get("entriesTruncated").getAsBoolean());
        assertTrue(config.has("nextEntriesOffset"));
        JsonObject args = new JsonObject();
        args.addProperty("entriesOffset", config.get("nextEntriesOffset").getAsInt());
        JsonObject pagedData = tool.execute(args).data().getAsJsonObject();
        JsonObject pagedConfig = pagedData.getAsJsonArray("configs").get(0).getAsJsonObject();
        assertEquals(config.get("nextEntriesOffset").getAsInt(), pagedConfig.get("entriesOffset").getAsInt());
        assertTrue(pagedConfig.getAsJsonArray("entries").size() > 0);
    }

    @Test
    void previewAndExecuteNormalizeWhitespaceArguments(@TempDir Path dir) throws Exception {
        Fixture f = fixture(dir);
        SettingsSetTool set = new SettingsSetTool(f.manager);
        JsonObject setArgs = new JsonObject();
        setArgs.addProperty("key", "  renderDistance  ");
        setArgs.add("value", new JsonPrimitive(20));
        assertTrue(set.preview(setArgs).contains("renderDistance"), set.preview(setArgs));
        assertTrue(set.execute(setArgs, ToolContext.none()).ok());

        ConfigWriteTool write = new ConfigWriteTool(f.manager, f.raw);
        JsonObject forgeArgs = new JsonObject();
        forgeArgs.addProperty("mode", " forge ");
        forgeArgs.addProperty("mod", " m ");
        forgeArgs.addProperty("type", " client ");
        forgeArgs.addProperty("path", " test.key ");
        forgeArgs.add("value", new JsonPrimitive("new"));
        String forgePreview = write.preview(forgeArgs);
        assertTrue(forgePreview.contains("test.key"), forgePreview);
        assertFalse(forgePreview.startsWith("Invalid"), forgePreview);
        assertTrue(write.execute(forgeArgs, ToolContext.none()).ok());

        Files.writeString(f.configDir.resolve("a.json"), "{\"a\":1}");
        JsonObject rawArgs = new JsonObject();
        rawArgs.addProperty("mode", " raw ");
        rawArgs.addProperty("file", " a.json ");
        rawArgs.addProperty("content", "{\"a\":2}");
        String rawPreview = write.preview(rawArgs);
        assertTrue(rawPreview.contains("+ "), rawPreview);
        assertTrue(write.execute(rawArgs, ToolContext.none()).ok());
        assertTrue(Files.readString(f.configDir.resolve("a.json")).contains("2"));
    }
}
