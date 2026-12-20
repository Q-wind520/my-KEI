package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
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

    private static void assertBasicTool(KeiTool tool, String name, JsonObject expected) throws Exception {
        assertEquals(name, tool.name());
        assertEquals(PermissionLevel.OBSERVE, tool.permission());
        assertFalse(tool.requiresConfirmation());
        assertFalse(tool.description().isBlank());
        assertEquals("object", tool.inputSchema().get("type").getAsString());
        ToolResult result = tool.execute(new JsonObject());
        assertTrue(result.ok(), result.error());
        assertEquals(expected, result.data());
    }

    @Test
    void basicToolsDelegateToQueries() throws Exception {
        FakeQueries q = queries();
        assertBasicTool(new GameStateTool(q), "game.state", q.values.get("game"));
        assertBasicTool(new PlayerStateTool(q), "player.state", q.values.get("player"));
        assertBasicTool(new PlayerInventoryTool(q), "player.inventory", q.values.get("inventory"));
        assertBasicTool(new SettingsGetTool(q), "settings.get", q.values.get("settings"));
        assertBasicTool(new GuiScreenTool(q), "gui.screen", q.values.get("screen"));
    }

    @Test
    void toolsReturnErrorInsteadOfThrowing() throws Exception {
        FakeQueries q = queries();
        q.failure = new IllegalStateException("not in world");
        for (KeiTool tool : new KeiTool[]{new GameStateTool(q), new PlayerStateTool(q), new PlayerInventoryTool(q),
                new SettingsGetTool(q), new GuiScreenTool(q), new WorldScanTool(q)}) {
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
}
