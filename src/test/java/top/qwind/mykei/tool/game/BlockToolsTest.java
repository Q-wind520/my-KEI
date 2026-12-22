package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.BlockActions;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class BlockToolsTest {
    private static final class FakeActions implements BlockActions {
        final List<String> calls = new ArrayList<>();
        JsonObject result = new JsonObject();
        Exception failure;

        @Override public JsonObject use(BlockPos pos, Direction faceOrNull, InteractionHand hand) throws Exception {
            calls.add("use:" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ":" + faceOrNull + ":" + hand);
            if (failure != null) throw failure;
            return result;
        }

        @Override public JsonObject mine(BlockPos pos, java.util.function.BooleanSupplier cancelled) throws Exception {
            calls.add("mine:" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ":cancel=" + cancelled.getAsBoolean());
            if (failure != null) throw failure;
            return result;
        }

        @Override public JsonObject useItem(InteractionHand hand, int holdTicks,
                                            java.util.function.BooleanSupplier cancelled) throws Exception {
            calls.add("item:" + hand + ":" + holdTicks + ":cancel=" + cancelled.getAsBoolean());
            if (failure != null) throw failure;
            return result;
        }
    }

    private static JsonObject args(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void blockUseParsesAndDelegates() throws Exception {
        FakeActions actions = new FakeActions();
        actions.result.addProperty("result", "SUCCESS");
        BlockUseTool tool = new BlockUseTool(actions);
        assertEquals("block.use", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.requiresConfirmation());
        assertTrue(tool.mutating());
        JsonObject schema = tool.inputSchema();
        assertTrue(schema.getAsJsonObject("properties").has("pos"));
        assertEquals("Use block at (1,2,3) face=auto hand=main",
                tool.preview(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3}}")));
        assertEquals("Use block at (1,2,3) face=north hand=offhand",
                tool.preview(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"face\":\"north\",\"hand\":\"offhand\"}")));
        ToolResult result = tool.execute(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"face\":\"north\",\"hand\":\"offhand\"}"),
                ToolContext.none());
        assertTrue(result.ok());
        assertSame(actions.result, result.data());
        assertEquals(List.of("use:1,2,3:north:OFF_HAND"), actions.calls);
        assertFalse(tool.execute(args("{}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3}}"),
                new ToolContext(() -> true, new ActionController())).ok());
        assertEquals(1, actions.calls.size());
    }

    @Test
    void blockMineHandlesBrokenCancelledTimedOutAndErrors() throws Exception {
        FakeActions actions = new FakeActions();
        BlockMineTool tool = new BlockMineTool(actions);
        assertEquals("block.mine", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.mutating());
        assertEquals("Mine block at (4,5,6)", tool.preview(args("{\"pos\":{\"x\":4,\"y\":5,\"z\":6}}")));
        actions.result = args("{\"broken\":true,\"cancelled\":false,\"timedOut\":false}");
        assertTrue(tool.execute(args("{\"pos\":{\"x\":4,\"y\":5,\"z\":6}}"), ToolContext.none()).ok());
        assertEquals(List.of("mine:4,5,6:cancel=false"), actions.calls);
        actions.result = args("{\"broken\":false,\"cancelled\":true,\"timedOut\":false}");
        ToolResult cancelled = tool.execute(args("{\"pos\":{\"x\":4,\"y\":5,\"z\":6}}"), ToolContext.none());
        assertFalse(cancelled.ok());
        assertTrue(cancelled.error().toLowerCase().contains("cancel"));
        actions.result = args("{\"broken\":false,\"cancelled\":false,\"timedOut\":true}");
        ToolResult timedOut = tool.execute(args("{\"pos\":{\"x\":4,\"y\":5,\"z\":6}}"), ToolContext.none());
        assertFalse(timedOut.ok());
        assertTrue(timedOut.error().toLowerCase().contains("timed out"));
        actions.failure = new IllegalStateException("blocked");
        ToolResult blocked = tool.execute(args("{\"pos\":{\"x\":4,\"y\":5,\"z\":6}}"), ToolContext.none());
        assertFalse(blocked.ok());
        assertTrue(blocked.error().contains("blocked"));
        actions.failure = null;
        int before = actions.calls.size();
        assertFalse(tool.execute(args("{}"), ToolContext.none()).ok());
        assertEquals(before, actions.calls.size());
    }

    @Test
    void itemUseHandlesHoldTicksAndValidation() throws Exception {
        FakeActions actions = new FakeActions();
        ItemUseTool tool = new ItemUseTool(actions);
        assertEquals("item.use", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.mutating());
        assertTrue(tool.preview(args("{}")).contains("main"));
        assertEquals("Use held item (offhand, holdTicks=20)", tool.preview(args("{\"hand\":\"offhand\",\"holdTicks\":20}")));
        assertTrue(tool.execute(args("{}"), ToolContext.none()).ok());
        assertTrue(tool.execute(args("{\"hand\":\"offhand\",\"holdTicks\":20}"), ToolContext.none()).ok());
        assertEquals(List.of("item:MAIN_HAND:0:cancel=false", "item:OFF_HAND:20:cancel=false"), actions.calls);
        assertFalse(tool.execute(args("{\"holdTicks\":201}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"holdTicks\":-1}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"hand\":\"left\"}"), ToolContext.none()).ok());
        assertEquals(2, actions.calls.size());
    }

    @Test
    void itemUseCancelledDataReturnsCancelledError() throws Exception {
        FakeActions actions = new FakeActions();
        actions.result = args("{\"cancelled\":true}");
        ItemUseTool tool = new ItemUseTool(actions);
        ToolResult result = tool.execute(args("{\"holdTicks\":20}"), ToolContext.none());
        assertFalse(result.ok());
        assertTrue(result.error().toLowerCase().contains("cancel"));
    }

    @Test
    void itemUseAbortedDataReturnsError() throws Exception {
        FakeActions actions = new FakeActions();
        actions.result = args("{\"aborted\":true,\"reason\":\"Player is no longer able to continue\"}");
        ItemUseTool tool = new ItemUseTool(actions);
        ToolResult result = tool.execute(args("{\"holdTicks\":20}"), ToolContext.none());
        assertFalse(result.ok());
        assertTrue(result.error().contains("no longer able"));
    }

    @Test
    void blockUseManyParsesTargetsAndDelegatesBatch() throws Exception {
        final int[] called = {0};
        BlockActions actions = new BlockActions() {
            @Override public JsonObject use(BlockPos pos, net.minecraft.core.Direction face,
                                             net.minecraft.world.InteractionHand hand) throws Exception {
                called[0]++;
                JsonObject out = new JsonObject();
                out.addProperty("result", "SUCCESS");
                return out;
            }
            @Override public JsonObject mine(BlockPos pos, java.util.function.BooleanSupplier cancelled) { return new JsonObject(); }
            @Override public JsonObject useItem(net.minecraft.world.InteractionHand hand, int holdTicks,
                                                java.util.function.BooleanSupplier cancelled) { return new JsonObject(); }
        };
        BlockUseManyTool tool = new BlockUseManyTool(actions);
        assertEquals("block.use_many", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.requiresConfirmation());
        JsonObject args = args("{\"targets\":[{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"face\":\"up\"},"
                + "{\"pos\":{\"x\":4,\"y\":5,\"z\":6}}]}");
        assertTrue(tool.preview(args).contains("Use 2 blocks"));
        ToolResult result = tool.execute(args, ToolContext.none());
        assertTrue(result.ok(), result.error());
        assertEquals(2, called[0]);
        assertEquals(2, result.data().getAsJsonObject().get("succeeded").getAsInt());
        assertFalse(tool.execute(args("{\"targets\":[]}"), ToolContext.none()).ok());
        assertFalse(tool.execute(new JsonObject(), ToolContext.none()).ok());
        ToolResult cancelled = tool.execute(args, new ToolContext(() -> true, new ActionController()));
        assertFalse(cancelled.ok());
    }
}
