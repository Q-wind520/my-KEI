package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.InputActions;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class InputToolsTest {
    private static final class FakeInput implements InputActions {
        final List<String> calls = new ArrayList<>();
        JsonObject result = new JsonObject();
        Exception failure;
        int releases;

        @Override public JsonObject mouseMove(int x, int y) throws Exception { return record("move:" + x + "," + y); }
        @Override public JsonObject click(int x, int y, String button) throws Exception { return record("click:" + x + "," + y + ":" + button); }
        @Override public JsonObject key(String keyName, String action, int modifiers) throws Exception { return record("key:" + keyName + ":" + action + ":" + modifiers); }
        @Override public JsonObject scroll(int x, int y, double delta) throws Exception { return record("scroll:" + x + "," + y + ":" + delta); }
        @Override public JsonObject typeText(String text) throws Exception { return record("text:" + text); }
        @Override public void releaseAll() { releases++; }

        private JsonObject record(String call) throws Exception {
            calls.add(call);
            if (failure != null) throw failure;
            return result;
        }
    }

    private static JsonObject args(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static void assertMeta(KeiToolLike tool, String name, String preview) {
        assertEquals(name, tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.mutating());
        assertTrue(tool.requiresConfirmation());
        assertNotNull(tool.preview(args(preview)));
    }

    private interface KeiToolLike {
        String name();
        PermissionLevel permission();
        boolean mutating();
        boolean requiresConfirmation();
        String preview(JsonObject args);
        ToolResult execute(JsonObject args, ToolContext ctx);
    }

    private static KeiToolLike wrap(top.qwind.mykei.tool.KeiTool tool) {
        return new KeiToolLike() {
            @Override public String name() { return tool.name(); }
            @Override public PermissionLevel permission() { return tool.permission(); }
            @Override public boolean mutating() { return tool.mutating(); }
            @Override public boolean requiresConfirmation() { return tool.requiresConfirmation(); }
            @Override public String preview(JsonObject args) { return tool.preview(args); }
            @Override public ToolResult execute(JsonObject args, ToolContext ctx) {
                try {
                    return tool.execute(args, ctx);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        };
    }

    @Test
    void allInputToolsMetadataAndArgumentValidation() throws Exception {
        FakeInput input = new FakeInput();
        InputMouseMoveTool move = new InputMouseMoveTool(input);
        assertMeta(wrap(move), "input.mouse_move", "{\"x\":10,\"y\":20}");
        assertEquals("Move cursor to (10,20) on current screen", move.preview(args("{\"x\":10,\"y\":20}")));
        assertTrue(move.execute(args("{\"x\":10,\"y\":20}"), ToolContext.none()).ok());
        assertFalse(move.execute(args("{\"x\":10}"), ToolContext.none()).ok());

        InputClickTool click = new InputClickTool(input);
        assertMeta(wrap(click), "input.click", "{\"x\":10,\"y\":20,\"button\":\"right\"}");
        assertEquals("Click right at (10,20) on current screen", click.preview(args("{\"x\":10,\"y\":20,\"button\":\"right\"}")));
        assertTrue(click.execute(args("{\"x\":10,\"y\":20,\"button\":\"right\"}"), ToolContext.none()).ok());
        assertFalse(click.execute(args("{\"x\":10,\"y\":20,\"button\":\"extra\"}"), ToolContext.none()).ok());

        InputKeyTool key = new InputKeyTool(input);
        assertMeta(wrap(key), "input.key", "{\"key\":\"escape\"}");
        assertEquals("Press key escape (tap)", key.preview(args("{\"key\":\"escape\"}")));
        assertTrue(key.execute(args("{\"key\":\"e\",\"action\":\"press\",\"modifiers\":1}"), ToolContext.none()).ok());
        assertFalse(key.execute(args("{\"key\":\"\"}"), ToolContext.none()).ok());
        assertFalse(key.execute(args("{\"key\":\"e\",\"action\":\"hold\"}"), ToolContext.none()).ok());

        InputScrollTool scroll = new InputScrollTool(input);
        assertMeta(wrap(scroll), "input.scroll", "{\"x\":10,\"y\":20,\"delta\":-2.5}");
        assertTrue(scroll.execute(args("{\"x\":10,\"y\":20,\"delta\":-2.5}"), ToolContext.none()).ok());
        assertFalse(scroll.execute(args("{\"x\":10,\"y\":20}"), ToolContext.none()).ok());

        InputTextTool text = new InputTextTool(input);
        assertMeta(wrap(text), "input.text", "{\"text\":\"hello\"}");
        assertEquals("Type text (5 chars)", text.preview(args("{\"text\":\"hello\"}")));
        assertTrue(text.execute(args("{\"text\":\"hello\"}"), ToolContext.none()).ok());
        assertFalse(text.execute(args("{\"text\":\"\"}"), ToolContext.none()).ok());
        assertFalse(text.execute(args("{\"text\":\"" + "x".repeat(257) + "\"}"), ToolContext.none()).ok());

        assertEquals(List.of("move:10,20", "click:10,20:right", "key:e:press:1", "scroll:10,20:-2.5", "text:hello"), input.calls);
    }

    @Test
    void cancellationReleasesInputAndSkipsAction() {
        FakeInput input = new FakeInput();
        InputClickTool click = new InputClickTool(input);
        ToolResult result = click.execute(args("{\"x\":1,\"y\":2}"), new ToolContext(() -> true, new ActionController()));
        assertFalse(result.ok());
        assertTrue(result.error().toLowerCase().contains("cancel"));
        assertTrue(input.calls.isEmpty());
        assertEquals(1, input.releases);
    }

    @Test
    void serviceErrorsBecomeToolErrors() {
        FakeInput input = new FakeInput();
        input.failure = new IllegalStateException("Input fallback refuses to operate KEI OS");
        InputTextTool text = new InputTextTool(input);
        ToolResult result = text.execute(args("{\"text\":\"hi\"}"), ToolContext.none());
        assertFalse(result.ok());
        assertTrue(result.error().contains("KEI OS"));
    }
}
