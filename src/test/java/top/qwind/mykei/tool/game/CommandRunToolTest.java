package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class CommandRunToolTest {
    @Test
    void metadataAndSchema() {
        CommandRunTool tool = new CommandRunTool(cmd -> new JsonObject());
        assertEquals("command.run", tool.name());
        assertEquals(PermissionLevel.OPERATOR, tool.permission());
        assertTrue(tool.requiresConfirmation());
        assertFalse(tool.alwaysConfirm());
        assertTrue(tool.mutating());
        JsonObject schema = tool.inputSchema();
        assertEquals("object", schema.get("type").getAsString());
        assertTrue(schema.getAsJsonObject("properties").has("command"));
        assertTrue(schema.getAsJsonObject("properties").has("commands"));
    }

    @Test
    void previewNormalizesAndTruncates() {
        CommandRunTool tool = new CommandRunTool(cmd -> new JsonObject());
        JsonObject args = new JsonObject();
        args.addProperty("command", "  /give @s diamond 1");
        assertEquals("Run command: /give @s diamond 1", tool.preview(args));
        JsonObject invalid = new JsonObject();
        invalid.addProperty("command", "   ");
        assertTrue(tool.preview(invalid).startsWith("Run command:"));
        JsonObject longArgs = new JsonObject();
        longArgs.addProperty("command", "say " + "x".repeat(1000));
        assertTrue(tool.preview(longArgs).length() <= 500);
    }

    @Test
    void executesNormalizedCommandAndReturnsData() throws Exception {
        List<String> seen = new ArrayList<>();
        JsonObject data = new JsonObject();
        data.addProperty("success", true);
        CommandRunTool tool = new CommandRunTool(cmd -> {
            seen.add(cmd);
            return data;
        });
        JsonObject args = new JsonObject();
        args.addProperty("command", "/time set day");
        ToolResult result = tool.execute(args, ToolContext.none());
        assertTrue(result.ok());
        assertSame(data, result.data());
        assertEquals(List.of("time set day"), seen);
    }

    @Test
    void rejectsBlankMissingAndNonStringCommand() {
        CommandRunTool tool = new CommandRunTool(cmd -> {
            throw new AssertionError("should not run");
        });
        JsonObject blank = new JsonObject();
        blank.addProperty("command", "  ");
        assertFalse(tool.execute(blank, ToolContext.none()).ok());
        assertFalse(tool.execute(new JsonObject(), ToolContext.none()).ok());
        JsonObject number = new JsonObject();
        number.addProperty("command", 42);
        assertFalse(tool.execute(number, ToolContext.none()).ok());
    }

    @Test
    void executorErrorsBecomeErrorResult() {
        CommandRunTool tool = new CommandRunTool(cmd -> {
            throw new IllegalStateException("bridge down");
        });
        JsonObject args = new JsonObject();
        args.addProperty("command", "say hi");
        ToolResult result = tool.execute(args, ToolContext.none());
        assertFalse(result.ok());
        assertTrue(result.error().contains("bridge down"));
    }

    @Test
    void cancelledContextSkipsExecutor() {
        List<String> seen = new ArrayList<>();
        CommandRunTool tool = new CommandRunTool(cmd -> {
            seen.add(cmd);
            return new JsonObject();
        });
        JsonObject args = new JsonObject();
        args.addProperty("command", "say hi");
        ToolResult result = tool.execute(args, new ToolContext(() -> true, new ActionController()));
        assertFalse(result.ok());
        assertTrue(seen.isEmpty());
        assertTrue(result.error().toLowerCase().contains("cancel"));
    }

    @Test
    void batchCommandsPreviewAndExecuteUseRunAll() throws Exception {
        List<String> seen = new ArrayList<>();
        CommandRunTool tool = new CommandRunTool(new CommandExecutor() {
            @Override public JsonObject run(String rawCommand) {
                seen.add(rawCommand);
                JsonObject out = new JsonObject();
                out.addProperty("command", rawCommand);
                out.addProperty("success", true);
                return out;
            }
        });
        JsonArray commands = new JsonArray();
        commands.add("/time set day");
        commands.add("say hi");
        JsonObject args = new JsonObject();
        args.add("commands", commands);
        assertTrue(tool.preview(args).contains("2 commands"));
        assertTrue(tool.preview(args).contains("/time set day"));
        ToolResult result = tool.execute(args, ToolContext.none());
        assertTrue(result.ok(), result.error());
        assertEquals(List.of("time set day", "say hi"), seen);
        JsonObject data = result.data().getAsJsonObject();
        assertEquals(2, data.getAsJsonArray("commands").size());
        assertTrue(data.get("allSuccess").getAsBoolean());

        JsonObject both = new JsonObject();
        both.addProperty("command", "say x");
        both.add("commands", commands);
        assertFalse(tool.execute(both, ToolContext.none()).ok());
        JsonArray tooMany = new JsonArray();
        for (int i = 0; i < 17; i++) tooMany.add("say " + i);
        JsonObject tooManyArgs = new JsonObject();
        tooManyArgs.add("commands", tooMany);
        assertFalse(tool.execute(tooManyArgs, ToolContext.none()).ok());
    }
}
