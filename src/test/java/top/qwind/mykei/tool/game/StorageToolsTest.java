package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.StorageActions;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class StorageToolsTest {
    static final class FakeStorage implements StorageActions {
        final List<String> calls = new ArrayList<>();
        JsonObject result = new JsonObject();
        Exception failure;

        private JsonObject returnOrThrow() throws Exception {
            if (failure != null) {
                throw failure;
            }
            return result;
        }

        @Override public JsonObject list() throws Exception {
            calls.add("list");
            return returnOrThrow();
        }

        @Override public JsonObject read(String storage, int offset, int limit) throws Exception {
            calls.add("read:" + storage + ":" + offset + ":" + limit);
            return returnOrThrow();
        }

        @Override public JsonObject take(String storage, int storageSlot, int playerSlot, int count) throws Exception {
            calls.add("take:" + storage + ":" + storageSlot + ":" + playerSlot + ":" + count);
            return returnOrThrow();
        }

        @Override public JsonObject put(String storage, int playerSlot, int storageSlot, int count) throws Exception {
            calls.add("put:" + storage + ":" + playerSlot + ":" + storageSlot + ":" + count);
            return returnOrThrow();
        }

        @Override public JsonObject takeAll(String storage) throws Exception {
            calls.add("takeAll:" + storage);
            return returnOrThrow();
        }

        @Override public JsonObject putAll(String storage, String itemId) throws Exception {
            calls.add("putAll:" + storage + ":" + itemId);
            return returnOrThrow();
        }
    }

    private static JsonObject args(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    @Test
    void listAndReadToolsAreObserve() throws Exception {
        FakeStorage storage = new FakeStorage();
        storage.result.addProperty("okField", true);

        StorageListTool list = new StorageListTool(storage);
        assertEquals("storage.list", list.name());
        assertEquals(PermissionLevel.OBSERVE, list.permission());
        assertFalse(list.requiresConfirmation());
        assertFalse(list.mutating());
        ToolResult listed = list.execute(new JsonObject());
        assertTrue(listed.ok(), listed.error());
        assertTrue(listed.toJson().contains("\"okField\":true"));

        StorageReadTool read = new StorageReadTool(storage);
        assertEquals("storage.read", read.name());
        assertEquals(PermissionLevel.OBSERVE, read.permission());
        assertFalse(read.mutating());
        assertEquals("Read storage backpack:inventory:35",
                read.preview(args("{\"storage\":\"backpack:inventory:35\"}")));
        ToolResult page = read.execute(args("{\"storage\":\"backpack:inventory:35\",\"offset\":2,\"limit\":10}"));
        assertTrue(page.ok(), page.error());
        assertEquals(List.of("list", "read:backpack:inventory:35:2:10"), storage.calls);
        assertFalse(read.execute(args("{\"storage\":\"x\",\"offset\":-1}")).ok());
        assertFalse(read.execute(args("{\"storage\":\"x\",\"limit\":0}")).ok());
        assertFalse(read.execute(args("{\"storage\":\"x\",\"limit\":129}")).ok());
        assertFalse(read.execute(new JsonObject()).ok());
        assertFalse(read.execute(args("{\"storage\":\"x\"}"), new ToolContext(() -> true,
                new ActionController())).ok());
        assertEquals(2, storage.calls.size());
    }

    @Test
    void takeAndPutToolsDelegateAndValidate() throws Exception {
        FakeStorage storage = new FakeStorage();
        StorageTakeTool take = new StorageTakeTool(storage);
        assertEquals("storage.take", take.name());
        assertEquals(PermissionLevel.PLAY, take.permission());
        assertTrue(take.requiresConfirmation());
        assertTrue(take.mutating());
        assertEquals("Take from storage backpack:inventory:35 slot 2 to inventory slot 0 (count=64)",
                take.preview(args("{\"storage\":\"backpack:inventory:35\",\"storageSlot\":2,\"playerSlot\":0}")));
        ToolResult taken = take.execute(args("{\"storage\":\"backpack:inventory:35\",\"storageSlot\":2,\"playerSlot\":0}"));
        assertTrue(taken.ok(), taken.error());
        assertTrue(take.execute(args("{\"storage\":\"x\",\"storageSlot\":1,\"playerSlot\":4,\"count\":5}")).ok());
        assertEquals(List.of("take:backpack:inventory:35:2:0:64", "take:x:1:4:5"), storage.calls);
        assertFalse(take.execute(args("{\"storage\":\"x\",\"playerSlot\":0}")).ok());
        assertFalse(take.execute(args("{\"storage\":\"x\",\"storageSlot\":0,\"playerSlot\":41}")).ok());
        assertFalse(take.execute(args("{\"storage\":\"x\",\"storageSlot\":0,\"playerSlot\":0,\"count\":0}")).ok());
        assertFalse(take.execute(args("{\"storage\":\"x\",\"storageSlot\":0,\"playerSlot\":0}"),
                new ToolContext(() -> true, new ActionController())).ok());
        assertEquals(2, storage.calls.size());

        StoragePutTool put = new StoragePutTool(storage);
        assertEquals("storage.put", put.name());
        assertEquals(PermissionLevel.PLAY, put.permission());
        assertTrue(put.requiresConfirmation());
        assertTrue(put.mutating());
        assertEquals("Put 5 from inventory slot 4 to storage backpack:inventory:35 slot 2",
                put.preview(args("{\"storage\":\"backpack:inventory:35\",\"playerSlot\":4,\"storageSlot\":2,\"count\":5}")));
        assertTrue(put.execute(args("{\"storage\":\"backpack:inventory:35\",\"playerSlot\":4,\"storageSlot\":2,\"count\":5}")).ok());
        assertTrue(put.execute(args("{\"storage\":\"x\",\"playerSlot\":0,\"storageSlot\":1}")).ok());
        assertEquals(List.of("put:backpack:inventory:35:4:2:5", "put:x:0:1:64"), storage.calls.subList(2, 4));
        assertFalse(put.execute(args("{\"storage\":\"x\",\"playerSlot\":0}")).ok());
        assertFalse(put.execute(args("{\"storage\":\"x\",\"playerSlot\":0,\"storageSlot\":1,\"count\":65}")).ok());
        storage.failure = new IllegalStateException("slot does not accept this item");
        assertTrue(put.execute(args("{\"storage\":\"x\",\"playerSlot\":0,\"storageSlot\":1}")).error()
                .contains("slot does not accept"));
    }

    @Test
    void bulkToolsDelegateAndCheckCancellation() throws Exception {
        FakeStorage storage = new FakeStorage();
        StorageTakeAllTool takeAll = new StorageTakeAllTool(storage);
        assertEquals("storage.take_all", takeAll.name());
        assertEquals(PermissionLevel.PLAY, takeAll.permission());
        assertTrue(takeAll.requiresConfirmation());
        assertEquals("Take all items from storage backpack:inventory:35 into player main inventory",
                takeAll.preview(args("{\"storage\":\"backpack:inventory:35\"}")));
        assertTrue(takeAll.execute(args("{\"storage\":\"backpack:inventory:35\"}")).ok());
        assertFalse(takeAll.execute(new JsonObject()).ok());
        assertFalse(takeAll.execute(args("{\"storage\":\"x\"}"),
                new ToolContext(() -> true, new ActionController())).ok());

        StoragePutAllTool putAll = new StoragePutAllTool(storage);
        assertEquals("storage.put_all", putAll.name());
        assertEquals(PermissionLevel.PLAY, putAll.permission());
        assertTrue(putAll.requiresConfirmation());
        assertTrue(putAll.preview(args("{\"storage\":\"backpack:inventory:35\",\"itemId\":\"minecraft:dirt\"}"))
                .contains("minecraft:dirt"));
        assertTrue(putAll.preview(args("{\"storage\":\"backpack:inventory:35\"}")).contains("held item"));
        assertTrue(putAll.execute(args("{\"storage\":\"backpack:inventory:35\",\"itemId\":\"minecraft:dirt\"}")).ok());
        assertTrue(putAll.execute(args("{\"storage\":\"backpack:inventory:35\"}")).ok());
        assertEquals(List.of("takeAll:backpack:inventory:35",
                "putAll:backpack:inventory:35:minecraft:dirt", "putAll:backpack:inventory:35:null"), storage.calls);
        assertFalse(putAll.execute(args("{\"itemId\":\"x\"}")).ok());
        assertTrue(putAll.inputSchema().getAsJsonObject("properties").has("itemId"));
    }
}
