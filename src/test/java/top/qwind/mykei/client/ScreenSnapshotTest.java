package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class ScreenSnapshotTest {
    @Test
    void serializesSlotsAndWidgetsWithExpectedFields() {
        ScreenSnapshot snapshot = new ScreenSnapshot();
        snapshot.setHeader("ChestScreen", "箱子", "container");
        snapshot.addSlot(0, 10, 20, true, true, "minecraft:diamond", "钻石", 3);
        snapshot.addSlot(1, 28, 20, false, true, null, null, 0);
        snapshot.addWidget("Button", 5, 6, 70, 18, "Done", true, true);
        JsonObject json = snapshot.toJson();
        assertTrue(json.get("readable").getAsBoolean());
        assertEquals("ChestScreen", json.get("screen").getAsString());
        assertEquals("箱子", json.get("title").getAsString());
        assertEquals("container", json.get("kind").getAsString());
        JsonArray slots = json.getAsJsonArray("slots");
        assertEquals(2, slots.size());
        JsonObject first = slots.get(0).getAsJsonObject();
        assertEquals(0, first.get("slot").getAsInt());
        assertEquals(10, first.get("x").getAsInt());
        assertTrue(first.get("container").getAsBoolean());
        assertEquals("minecraft:diamond", first.getAsJsonObject("item").get("id").getAsString());
        assertEquals(3, first.getAsJsonObject("item").get("count").getAsInt());
        assertFalse(slots.get(1).getAsJsonObject().has("item"));
        JsonObject widget = json.getAsJsonArray("widgets").get(0).getAsJsonObject();
        assertEquals("Button", widget.get("type").getAsString());
        assertEquals("Done", widget.get("message").getAsString());
        assertFalse(json.has("truncated"));
    }

    @Test
    void truncatesListsAndLongMessages() {
        ScreenSnapshot snapshot = new ScreenSnapshot();
        snapshot.setHeader("BigScreen", "Big", "screen");
        for (int i = 0; i < ScreenSnapshot.MAX_SLOTS + 5; i++) {
            snapshot.addSlot(i, i, i, false, true, "minecraft:stone", "石头", 1);
        }
        for (int i = 0; i < ScreenSnapshot.MAX_WIDGETS + 5; i++) {
            snapshot.addWidget("Button", 0, 0, 10, 10, "x".repeat(200), true, true);
        }
        JsonObject json = snapshot.toJson();
        int slotCount = json.has("slots") ? json.getAsJsonArray("slots").size() : 0;
        int widgetCount = json.has("widgets") ? json.getAsJsonArray("widgets").size() : 0;
        assertTrue(slotCount <= ScreenSnapshot.MAX_SLOTS);
        assertTrue(widgetCount <= ScreenSnapshot.MAX_WIDGETS);
        assertTrue(slotCount > 0 && widgetCount > 0);
        assertTrue(json.get("truncated").getAsBoolean());
        assertTrue(json.toString().length() <= ScreenSnapshot.MAX_TEXT + 100);
        String msg = json.getAsJsonArray("widgets").get(0).getAsJsonObject().get("message").getAsString();
        assertTrue(msg.length() <= 123);
        assertTrue(msg.endsWith("..."));
    }

    @Test
    void capsTotalSerializedSize() {
        ScreenSnapshot snapshot = new ScreenSnapshot();
        snapshot.setHeader("Huge", "T".repeat(500), "screen");
        for (int i = 0; i < 120; i++) {
            snapshot.addWidget("Button", 1, 2, 3, 4, "y".repeat(120), true, true);
            snapshot.addSlot(i, 1, 2, true, true, "minecraft:very_long_item_identifier", "很长很长的名字", 64);
        }
        JsonObject json = snapshot.toJson();
        assertTrue(json.toString().length() <= ScreenSnapshot.MAX_TEXT + 200);
        assertTrue(json.get("truncated").getAsBoolean());
    }
}
