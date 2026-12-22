package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.tool.ToolResult;

class ScreenScreenshotToolTest {
    private static final class FakeQueries implements GameQueries {
        final List<Boolean> includeCalls = new ArrayList<>();
        Exception failure;
        Path image = Path.of("/tmp/fake.png");

        @Override public JsonObject gameState() { return new JsonObject(); }
        @Override public JsonObject playerState() { return new JsonObject(); }
        @Override public JsonObject inventory() { return new JsonObject(); }
        @Override public JsonObject settings() { return new JsonObject(); }
        @Override public JsonObject currentScreen() { return new JsonObject(); }
        @Override public JsonObject scanWorld(JsonObject args) { return new JsonObject(); }
        @Override public ScreenshotResult screenshot() throws Exception { return screenshot(false); }

        @Override public ScreenshotResult screenshot(boolean includeScreen) throws Exception {
            includeCalls.add(includeScreen);
            if (failure != null) throw failure;
            JsonObject data = new JsonObject();
            data.addProperty("includeScreen", includeScreen);
            return new ScreenshotResult(data, image);
        }
    }

    private static JsonObject args(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void includeScreenFlagIsPassedToQueriesAndDefaultFalse() {
        FakeQueries queries = new FakeQueries();
        ScreenScreenshotTool tool = new ScreenScreenshotTool(queries);
        assertTrue(tool.inputSchema().getAsJsonObject("properties").has("include_screen"));
        ToolResult first = tool.execute(new JsonObject());
        assertTrue(first.ok());
        assertEquals(List.of(false), queries.includeCalls);
        assertEquals(List.of(queries.image), first.images());
        ToolResult second = tool.execute(args("{\"include_screen\":true}"));
        assertTrue(second.ok());
        assertEquals(List.of(false, true), queries.includeCalls);
        assertTrue(second.data().getAsJsonObject().get("includeScreen").getAsBoolean());
        assertFalse(tool.execute(args("{\"include_screen\":\"yes\"}")).ok());
        assertEquals(2, queries.includeCalls.size());
    }

    @Test
    void includeScreenErrorIsReturned() {
        FakeQueries queries = new FakeQueries();
        queries.failure = new IllegalStateException("include_screen requires an open non-KEI screen");
        ScreenScreenshotTool tool = new ScreenScreenshotTool(queries);
        ToolResult result = tool.execute(args("{\"include_screen\":true}"));
        assertFalse(result.ok());
        assertTrue(result.error().contains("non-KEI screen"));
    }
}
