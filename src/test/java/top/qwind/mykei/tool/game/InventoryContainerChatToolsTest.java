package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.ChatActions;
import top.qwind.mykei.action.ContainerActions;
import top.qwind.mykei.action.InventoryActions;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class InventoryContainerChatToolsTest {
    private static JsonObject args(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static final class FakeInv implements InventoryActions {
        final List<String> calls = new ArrayList<>();
        JsonObject result = new JsonObject();
        Exception failure;

        @Override public JsonObject select(int slot) throws Exception {
            calls.add("select:" + slot);
            if (failure != null) throw failure;
            return result;
        }

        @Override public JsonObject move(int fromSlot, int toSlot, int count) throws Exception {
            calls.add("move:" + fromSlot + ":" + toSlot + ":" + count);
            if (failure != null) throw failure;
            return result;
        }
    }

    private static final class FakeContainer implements ContainerActions {
        final List<String> calls = new ArrayList<>();
        JsonObject result = new JsonObject();
        Exception failure;

        @Override public JsonObject read(BlockPos pos) throws Exception {
            calls.add("read:" + pos.getX() + "," + pos.getY() + "," + pos.getZ());
            if (failure != null) throw failure;
            return result;
        }

        @Override public JsonObject take(BlockPos pos, int containerSlot, int playerSlot, int count) throws Exception {
            calls.add("take:" + pos.getX() + ":" + containerSlot + ":" + playerSlot + ":" + count);
            if (failure != null) throw failure;
            return result;
        }

        @Override public JsonObject put(BlockPos pos, int playerSlot, int containerSlot, int count) throws Exception {
            calls.add("put:" + pos.getX() + ":" + playerSlot + ":" + containerSlot + ":" + count);
            if (failure != null) throw failure;
            return result;
        }
    }

    private static final class FakeChat implements ChatActions {
        final List<String> calls = new ArrayList<>();
        JsonObject result = new JsonObject();
        Exception failure;

        @Override public JsonObject send(String message) throws Exception {
            calls.add(message);
            if (failure != null) throw failure;
            return result;
        }
    }

    @Test
    void inventorySelectTool() throws Exception {
        FakeInv inv = new FakeInv();
        InventorySelectTool tool = new InventorySelectTool(inv);
        assertEquals("inventory.select", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.mutating());
        assertEquals("Select hotbar slot 3", tool.preview(args("{\"slot\":3}")));
        assertTrue(tool.execute(args("{\"slot\":3}"), ToolContext.none()).ok());
        assertEquals(List.of("select:3"), inv.calls);
        assertFalse(tool.execute(args("{\"slot\":9}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"slot\":3}"), new ToolContext(() -> true, new ActionController())).ok());
        assertEquals(1, inv.calls.size());
    }

    @Test
    void inventoryMoveTool() throws Exception {
        FakeInv inv = new FakeInv();
        InventoryMoveTool tool = new InventoryMoveTool(inv);
        assertEquals("inventory.move", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.mutating());
        assertEquals("Move all from slot 9 to slot 0", tool.preview(args("{\"fromSlot\":9,\"toSlot\":0}")));
        assertEquals("Move 5 from slot 9 to slot 0", tool.preview(args("{\"fromSlot\":9,\"toSlot\":0,\"count\":5}")));
        assertTrue(tool.execute(args("{\"fromSlot\":9,\"toSlot\":0}"), ToolContext.none()).ok());
        assertTrue(tool.execute(args("{\"fromSlot\":9,\"toSlot\":0,\"count\":5}"), ToolContext.none()).ok());
        assertEquals(List.of("move:9:0:0", "move:9:0:5"), inv.calls);
        assertFalse(tool.execute(args("{\"fromSlot\":41,\"toSlot\":0}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"fromSlot\":1,\"toSlot\":2,\"count\":0}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"fromSlot\":1,\"toSlot\":2,\"count\":65}"), ToolContext.none()).ok());
        assertEquals(2, inv.calls.size());
        inv.failure = new IllegalStateException("Source slot is empty");
        assertFalse(tool.execute(args("{\"fromSlot\":1,\"toSlot\":2}"), ToolContext.none()).ok());
    }

    @Test
    void containerReadToolIsObserveAndNoConfirm() throws Exception {
        FakeContainer container = new FakeContainer();
        ContainerReadTool tool = new ContainerReadTool(container);
        assertEquals("container.read", tool.name());
        assertEquals(PermissionLevel.OBSERVE, tool.permission());
        assertFalse(tool.requiresConfirmation());
        assertFalse(tool.mutating());
        assertEquals("Read container at (1,2,3)", tool.preview(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3}}")));
        assertTrue(tool.execute(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3}}"), ToolContext.none()).ok());
        assertEquals(List.of("read:1,2,3"), container.calls);
        assertFalse(tool.execute(args("{}"), ToolContext.none()).ok());
    }

    @Test
    void containerTakePutAndChatTools() throws Exception {
        FakeContainer container = new FakeContainer();
        ContainerTakeTool take = new ContainerTakeTool(container);
        ContainerPutTool put = new ContainerPutTool(container);
        assertEquals("container.take", take.name());
        assertEquals("container.put", put.name());
        assertEquals(PermissionLevel.PLAY, take.permission());
        assertTrue(take.mutating());
        assertEquals("Take from container (1,2,3) slot 2 to inventory slot 0 (count=64)",
                take.preview(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"containerSlot\":2,\"playerSlot\":0}")));
        assertEquals("Put 5 from inventory slot 4 to container (1,2,3) slot 2",
                put.preview(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"playerSlot\":4,\"containerSlot\":2,\"count\":5}")));
        assertTrue(take.execute(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"containerSlot\":2,\"playerSlot\":0}"),
                ToolContext.none()).ok());
        assertTrue(put.execute(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"playerSlot\":4,\"containerSlot\":2,\"count\":5}"),
                ToolContext.none()).ok());
        assertEquals(List.of("take:1:2:0:64", "put:1:4:2:5"), container.calls);
        assertFalse(take.execute(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"containerSlot\":2}"), ToolContext.none()).ok());
        assertFalse(take.execute(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"containerSlot\":2,\"playerSlot\":41}"),
                ToolContext.none()).ok());
        assertFalse(put.execute(args("{\"pos\":{\"x\":1,\"y\":2,\"z\":3},\"playerSlot\":4,\"containerSlot\":2,\"count\":0}"),
                ToolContext.none()).ok());
        assertEquals(2, container.calls.size());

        FakeChat chat = new FakeChat();
        ChatSendTool send = new ChatSendTool(chat);
        assertEquals("chat.send", send.name());
        assertEquals(PermissionLevel.PLAY, send.permission());
        assertTrue(send.mutating());
        assertEquals("Send chat: hello there", send.preview(args("{\"message\":\"hello there\"}")));
        assertTrue(send.execute(args("{\"message\":\"hello there\"}"), ToolContext.none()).ok());
        assertEquals(List.of("hello there"), chat.calls);
        assertFalse(send.execute(args("{\"message\":\"\"}"), ToolContext.none()).ok());
        assertFalse(send.execute(args("{\"message\":\"" + "x".repeat(257) + "\"}"), ToolContext.none()).ok());
        assertFalse(send.execute(args("{\"message\":\"hi\"}"), new ToolContext(() -> true, new ActionController())).ok());
        assertEquals(1, chat.calls.size());
        chat.failure = new IllegalStateException("not connected");
        assertFalse(send.execute(args("{\"message\":\"hi\"}"), ToolContext.none()).ok());
    }
}
