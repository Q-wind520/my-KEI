package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.InventoryActions;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class InventoryCraftToolTest {
    private static final class FakeInventory implements InventoryActions {
        final List<String> calls = new ArrayList<>();
        String recipeId;
        String item;
        int count = -1;
        BlockPos tablePos;
        JsonObject result = new JsonObject();
        Exception failure;

        @Override public JsonObject select(int slot) { return new JsonObject(); }

        @Override public JsonObject move(int fromSlot, int toSlot, int count) { return new JsonObject(); }

        @Override public JsonObject craft(String recipeId, String item, int count, BlockPos tablePos) throws Exception {
            this.recipeId = recipeId;
            this.item = item;
            this.count = count;
            this.tablePos = tablePos;
            calls.add("craft:" + recipeId + ":" + item + ":" + count + ":" + tablePos);
            if (failure != null) {
                throw failure;
            }
            return result;
        }
    }

    private static JsonObject args(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    @Test
    void toolMetadataSchemaAndPreview() {
        InventoryCraftTool tool = new InventoryCraftTool(new FakeInventory());
        assertEquals("inventory.craft", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.requiresConfirmation());
        assertTrue(tool.mutating());
        JsonObject schema = tool.inputSchema();
        JsonObject props = schema.getAsJsonObject("properties");
        assertTrue(props.has("item"));
        assertTrue(props.has("recipeId"));
        assertEquals(1, props.getAsJsonObject("count").get("minimum").getAsInt());
        assertEquals(64, props.getAsJsonObject("count").get("maximum").getAsInt());
        assertTrue(props.has("tablePos"));
        assertEquals("Craft 4x minecraft:iron_ingot (3x3 uses nearby crafting table)",
                tool.preview(args("{\"item\":\"minecraft:iron_ingot\",\"count\":4}")));
        assertEquals("Craft 2x recipe minecraft:planks at (1,2,3)",
                tool.preview(args("{\"recipeId\":\"minecraft:planks\",\"count\":2,\"tablePos\":{\"x\":1,\"y\":2,\"z\":3}}")));
        assertTrue(tool.preview(new JsonObject()).startsWith("Invalid inventory.craft arguments"));
        assertTrue(tool.preview(args("{\"item\":\"x\",\"count\":99}")).startsWith("Invalid inventory.craft arguments"));
    }

    @Test
    void executeDelegatesWithParsedArguments() throws Exception {
        FakeInventory inventory = new FakeInventory();
        inventory.result.addProperty("recipeId", "minecraft:planks");
        inventory.result.addProperty("crafted", 1);
        InventoryCraftTool tool = new InventoryCraftTool(inventory);
        ToolResult result = tool.execute(args("{\"item\":\"minecraft:planks\",\"count\":4}"));
        assertTrue(result.ok(), result.error());
        assertEquals(List.of("craft:null:minecraft:planks:4:null"), inventory.calls);
        assertEquals("minecraft:planks", inventory.item);
        assertEquals(4, inventory.count);
        assertNull(inventory.recipeId);
        assertTrue(dataString(result).contains("\"crafted\":1"));

        JsonObject withTable = args("{\"recipeId\":\"minecraft:iron_ingot\",\"count\":2,"
                + "\"tablePos\":{\"x\":10,\"y\":64,\"z\":-5}}");
        ToolResult second = tool.execute(withTable, ToolContext.none());
        assertTrue(second.ok(), second.error());
        assertEquals("minecraft:iron_ingot", inventory.recipeId);
        assertNull(inventory.item);
        assertEquals(2, inventory.count);
        assertEquals(new BlockPos(10, 64, -5), inventory.tablePos);
    }

    @Test
    void rejectsInvalidArgumentsAndCancelHandling() throws Exception {
        FakeInventory inventory = new FakeInventory();
        InventoryCraftTool tool = new InventoryCraftTool(inventory);
        assertFalse(tool.execute(new JsonObject()).ok());
        assertTrue(inventory.calls.isEmpty());
        assertFalse(tool.execute(args("{\"item\":\"   \"}")).ok());
        assertFalse(tool.execute(args("{\"item\":\"x\",\"count\":0}")).ok());
        assertFalse(tool.execute(args("{\"item\":\"x\",\"count\":65}")).ok());
        assertFalse(tool.execute(args("{\"item\":\"x\",\"tablePos\":{\"x\":1}}")).ok());
        assertTrue(inventory.calls.isEmpty());
        assertFalse(tool.execute(args("{\"item\":\"x\"}"), new ToolContext(() -> true, new ActionController())).ok());
        assertTrue(inventory.calls.isEmpty());

        inventory.failure = new IllegalStateException("3x3 crafting requires a crafting table within 4 blocks");
        ToolResult failed = tool.execute(args("{\"item\":\"x\"}"));
        assertFalse(failed.ok());
        assertTrue(failed.error().contains("crafting table within 4 blocks"));
    }

    private static String dataString(ToolResult result) {
        return result.toJson();
    }
}
