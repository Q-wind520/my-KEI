package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.io.TempDir;
import top.qwind.mykei.tool.ConfirmationResult;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolRegistry;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.ToolResult;

class BasicGameToolsTest {
    static final class FakeQueries implements GameQueries {
        final Map<String, JsonObject> values = new LinkedHashMap<>();
        RuntimeException failure;
        JsonObject lastScanArgs;

        JsonObject get(String key) {
            if (failure != null) {
                throw failure;
            }
            JsonObject value = values.get(key);
            if (value == null) {
                throw new IllegalStateException("missing " + key);
            }
            return value;
        }

        @Override public JsonObject gameState() { return get("game"); }
        @Override public JsonObject playerState() { return get("player"); }
        @Override public JsonObject inventory() { return get("inventory"); }
        @Override public JsonObject settings() { return get("settings"); }
        @Override public JsonObject currentScreen() { return get("screen"); }

        @Override
        public ScreenshotResult screenshot() {
            if (failure != null) {
                throw failure;
            }
            JsonObject data = new JsonObject();
            data.addProperty("path", "mykei/screenshots/test.png");
            return new ScreenshotResult(data, Path.of("test.png"));
        }

        @Override
        public JsonObject scanWorld(JsonObject args) {
            if (failure != null) {
                throw failure;
            }
            lastScanArgs = args.deepCopy();
            return get("scan");
        }
    }

    private static JsonObject sample(String key, String value) {
        JsonObject object = new JsonObject();
        object.addProperty(key, value);
        return object;
    }

    private static FakeQueries queries() {
        FakeQueries q = new FakeQueries();
        q.values.put("game", sample("dimension", "minecraft:overworld"));
        q.values.put("player", sample("name", "Q_wind520"));
        q.values.put("inventory", sample("selected", "minecraft:iron_pickaxe"));
        q.values.put("settings", sample("fov", "70"));
        q.values.put("screen", sample("readable", "true"));
        q.values.put("scan", sample("radius", "8"));
        return q;
    }

    @Test
    void toolsReturnErrorInsteadOfThrowing() throws Exception {
        FakeQueries q = queries();
        q.failure = new IllegalStateException("not in world");
        for (KeiTool tool : new KeiTool[]{new GameStateTool(q), new PlayerStateTool(q), new PlayerInventoryTool(q),
                new SettingsGetTool(q), new GuiScreenTool(q), new ScreenScreenshotTool(q), new WorldScanTool(q)}) {
            ToolResult result = tool.execute(new JsonObject());
            assertFalse(result.ok(), tool.name());
            assertTrue(result.error().contains("not in world"), tool.name());
        }
    }

    @Test
    void guiScreenCanReportOwnUi() throws Exception {
        FakeQueries q = queries();
        JsonObject own = new JsonObject();
        own.addProperty("readable", false);
        own.addProperty("reason", "own_ui");
        q.values.put("screen", own);
        ToolResult result = new GuiScreenTool(q).execute(new JsonObject());
        assertTrue(result.ok());
        assertTrue(result.toJson().contains("own_ui"));
        assertTrue(result.toJson().contains("\"readable\":false"));
    }

    @Test
    void screenshotToolAttachesCapturedImage() throws Exception {
        ToolResult result = new ScreenScreenshotTool(queries()).execute(new JsonObject());
        assertTrue(result.ok(), result.error());
        assertEquals(1, result.images().size());
        assertEquals("test.png", result.images().get(0).getFileName().toString());
        assertEquals("mykei/screenshots/test.png",
                result.data().getAsJsonObject().get("path").getAsString());
    }

    @Test
    void worldScanClampsRadiusAndPreservesOtherArgs() throws Exception {
        FakeQueries q = queries();
        WorldScanTool tool = new WorldScanTool(q);

        tool.execute(new JsonObject());
        assertEquals(8, q.lastScanArgs.get("radius").getAsInt());
        assertTrue(q.lastScanArgs.has("includeEntities"));

        JsonObject huge = new JsonObject();
        huge.addProperty("radius", 999);
        huge.addProperty("filter", "Iron");
        huge.addProperty("includeEntities", false);
        tool.execute(huge);
        assertEquals(16, q.lastScanArgs.get("radius").getAsInt());
        assertEquals("Iron", q.lastScanArgs.get("filter").getAsString());
        assertFalse(q.lastScanArgs.get("includeEntities").getAsBoolean());
        assertEquals(999, huge.get("radius").getAsInt());

        JsonObject negative = new JsonObject();
        negative.addProperty("radius", -5);
        tool.execute(negative);
        assertEquals(1, q.lastScanArgs.get("radius").getAsInt());

        JsonObject nonNumeric = new JsonObject();
        nonNumeric.add("radius", new JsonPrimitive("bad"));
        ToolResult result = tool.execute(nonNumeric);
        assertFalse(result.ok());
        assertTrue(tool.inputSchema().getAsJsonObject("properties").getAsJsonObject("radius").get("maximum").getAsInt() == 16);
    }

    @Test
    void playerInventoryMergesStorageMetadataAndFallsBackOnFailure() throws Exception {
        FakeQueries q = queries();
        StorageToolsTest.FakeStorage storage = new StorageToolsTest.FakeStorage();
        JsonObject list = new JsonObject();
        JsonArray storages = new JsonArray();
        JsonObject backpack = new JsonObject();
        backpack.addProperty("id", "backpack:inventory:37");
        storages.add(backpack);
        list.add("storages", storages);
        JsonArray curios = new JsonArray();
        JsonObject equipped = new JsonObject();
        equipped.addProperty("slot", "back");
        curios.add(equipped);
        list.add("curios", curios);
        storage.result = list;

        ToolResult merged = new PlayerInventoryTool(q, storage).execute(new JsonObject());
        assertTrue(merged.ok(), merged.error());
        JsonObject data = merged.data().getAsJsonObject();
        assertEquals("minecraft:iron_pickaxe", data.get("selected").getAsString());
        assertEquals("backpack:inventory:37",
                data.getAsJsonArray("storages").get(0).getAsJsonObject().get("id").getAsString());
        assertEquals("back", data.getAsJsonArray("curios").get(0).getAsJsonObject().get("slot").getAsString());
        assertEquals(java.util.List.of("list"), storage.calls);

        storage.failure = new IllegalStateException("storage unavailable");
        ToolResult fallback = new PlayerInventoryTool(q, storage).execute(new JsonObject());
        assertTrue(fallback.ok(), fallback.error());
        JsonObject fallbackData = fallback.data().getAsJsonObject();
        assertEquals("minecraft:iron_pickaxe", fallbackData.get("selected").getAsString());
        assertFalse(fallbackData.has("storages"));
        assertFalse(fallbackData.has("curios"));
    }

    @Test
    void settingsGetPagesCatalogAndKeepsValidJsonUnderDefaultLimit() throws Exception {
        FakeQueries q = queries();
        JsonObject settings = new JsonObject();
        settings.addProperty("language", "zh_cn");
        JsonObject options = new JsonObject();
        for (int i = 0; i < 60; i++) {
            options.addProperty("option" + i, i);
        }
        settings.add("options", options);
        JsonArray catalog = new JsonArray();
        for (int i = 0; i < 200; i++) {
            JsonObject entry = new JsonObject();
            entry.addProperty("key", "key." + i);
            entry.addProperty("category", i % 2 == 0 ? "video" : "controls");
            entry.addProperty("type", "KEYBIND");
            entry.addProperty("apply", "live");
            entry.addProperty("description", "A long description for key binding number " + i);
            catalog.add(entry);
        }
        settings.add("catalog", catalog);
        q.values.put("settings", settings);
        SettingsGetTool tool = new SettingsGetTool(q);

        JsonObject args = new JsonObject();
        args.addProperty("section", "controls");
        args.addProperty("limit", 200);
        ToolResult result = tool.execute(args);
        assertTrue(result.ok(), result.error());
        String json = result.toJson();
        assertTrue(json.length() <= 8000, "settings.get output must fit default limit: " + json.length());
        JsonObject data = result.data().getAsJsonObject();
        assertEquals(100, data.get("catalogTotal").getAsInt());
        assertTrue(data.getAsJsonArray("catalog").size() > 0);
        assertTrue(data.has("nextOffset"));
        JsonObject pagedArgs = new JsonObject();
        pagedArgs.addProperty("section", "controls");
        pagedArgs.addProperty("offset", data.get("nextOffset").getAsInt());
        ToolResult second = tool.execute(pagedArgs);
        assertTrue(second.ok());
        assertTrue(second.data().getAsJsonObject().getAsJsonArray("catalog").size() > 0);
        JsonObject keyArgs = new JsonObject();
        keyArgs.addProperty("key", "key.150");
        ToolResult keyed = tool.execute(keyArgs);
        assertEquals(1, keyed.data().getAsJsonObject().get("catalogTotal").getAsInt());
    }

    @Test
    void settingsGetBoundsLargeKeybindsAndHonorsRuntimeResultLimit(@TempDir Path dir) throws Exception {
        FakeQueries q = queries();
        JsonObject settings = new JsonObject();
        settings.addProperty("language", "zh_cn");
        JsonObject options = new JsonObject();
        JsonArray catalog = new JsonArray();
        for (int i = 0; i < 400; i++) {
            String key = "key.test.mod" + i;
            options.addProperty(key, "key.keyboard." + i);
            JsonObject entry = new JsonObject();
            entry.addProperty("key", key);
            entry.addProperty("category", "controls");
            entry.addProperty("type", "KEYBIND");
            entry.addProperty("apply", "live");
            entry.addProperty("description", "A long description for modded key binding number " + i);
            catalog.add(entry);
        }
        settings.add("options", options);
        settings.add("catalog", catalog);
        q.values.put("settings", settings);
        ToolRegistry registry = new ToolRegistry(dir,
                (name, args, summary) -> CompletableFuture.completedFuture(ConfirmationResult.ALLOW_ONCE), 1500);
        registry.register(new SettingsGetTool(q));
        ToolResult result = registry.execute("settings.get", new JsonObject(), PermissionLevel.OBSERVE);
        assertTrue(result.ok(), result.error());
        assertFalse(result.truncated(), result.toJson());
        assertTrue(result.toJson().length() <= 1500, "length=" + result.toJson().length());
        JsonObject data = JsonParser.parseString(result.toJson()).getAsJsonObject().getAsJsonObject("data");
        assertEquals(400, data.get("optionsTotal").getAsInt());
        assertEquals(400, data.get("catalogTotal").getAsInt());
        assertTrue(data.getAsJsonObject("options").size() > 0);
        JsonArray catalogPage = data.getAsJsonArray("catalog");
        assertTrue(catalogPage.size() > 0);
        assertTrue(data.has("nextOptionsOffset") || data.has("nextOffset"));
    }
}
