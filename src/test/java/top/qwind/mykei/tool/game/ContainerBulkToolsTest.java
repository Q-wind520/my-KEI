package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.ContainerActions;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class ContainerBulkToolsTest {
    static final class FakeContainerActions implements ContainerActions {
        BlockPos takeAllPos;
        BlockPos putAllPos;
        String itemId;
        @Override public JsonObject read(BlockPos pos) { return new JsonObject(); }
        @Override public JsonObject take(BlockPos pos, int c, int p, int count) { return new JsonObject(); }
        @Override public JsonObject put(BlockPos pos, int p, int c, int count) { return new JsonObject(); }
        @Override public JsonObject takeAll(BlockPos pos) {
            takeAllPos = pos;
            JsonObject out = new JsonObject();
            out.addProperty("moved", 64);
            return out;
        }
        @Override public JsonObject putAll(BlockPos pos, String itemId) {
            putAllPos = pos; this.itemId = itemId;
            JsonObject out = new JsonObject();
            out.addProperty("moved", 16);
            return out;
        }
    }

    @Test
    void takeAllAndPutAllTools() {
        FakeContainerActions actions = new FakeContainerActions();
        ContainerTakeAllTool take = new ContainerTakeAllTool(actions);
        assertEquals("container.take_all", take.name());
        assertEquals(PermissionLevel.PLAY, take.permission());
        assertTrue(take.requiresConfirmation());
        JsonObject args = com.google.gson.JsonParser.parseString("{\"pos\":{\"x\":1,\"y\":2,\"z\":3}}")
                .getAsJsonObject();
        assertTrue(take.preview(args).contains("Take all"));
        ToolResult r = take.execute(args, ToolContext.none());
        assertTrue(r.ok(), r.error());
        assertEquals(new BlockPos(1, 2, 3), actions.takeAllPos);
        assertFalse(take.execute(new JsonObject(), ToolContext.none()).ok());

        ContainerPutAllTool put = new ContainerPutAllTool(actions);
        assertEquals("container.put_all", put.name());
        JsonObject putArgs = com.google.gson.JsonParser.parseString(
                "{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"itemId\":\"minecraft:dirt\"}").getAsJsonObject();
        assertTrue(put.preview(putArgs).contains("minecraft:dirt"));
        ToolResult pr = put.execute(putArgs, ToolContext.none());
        assertTrue(pr.ok(), pr.error());
        assertEquals("minecraft:dirt", actions.itemId);
        ToolResult cancelled = put.execute(putArgs, new ToolContext(() -> true, new ActionController()));
        assertFalse(cancelled.ok());
    }
}
