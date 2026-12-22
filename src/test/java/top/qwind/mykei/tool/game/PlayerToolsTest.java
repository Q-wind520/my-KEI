package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.PlayerActions;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class PlayerToolsTest {
    static final class FakePlayerActions implements PlayerActions {
        BlockPos movePos;
        int maxDistance;
        Double lookX, lookY, lookZ;
        Integer entityId;
        Float yaw, pitch;
        boolean cancelObserved;

        @Override public JsonObject moveTo(BlockPos feetPos, int maxDistance, java.util.function.BooleanSupplier cancelled) {
            this.movePos = feetPos; this.maxDistance = maxDistance; this.cancelObserved = cancelled.getAsBoolean();
            JsonObject out = new JsonObject();
            out.addProperty("moved", true);
            return out;
        }
        @Override public JsonObject lookAt(Double x, Double y, Double z, BlockPos pos, Integer entityId) {
            this.lookX = x; this.lookY = y; this.lookZ = z; this.entityId = entityId;
            JsonObject out = new JsonObject();
            out.addProperty("yaw", 10);
            out.addProperty("pitch", 20);
            return out;
        }
        @Override public JsonObject rotate(Float yaw, Float pitch) {
            this.yaw = yaw; this.pitch = pitch;
            JsonObject out = new JsonObject();
            out.addProperty("yaw", yaw == null ? 0 : yaw);
            out.addProperty("pitch", pitch == null ? 0 : pitch);
            return out;
        }
    }

    private static JsonObject args(String json) {
        return com.google.gson.JsonParser.parseString(json).getAsJsonObject();
    }

    @Test
    void moveToToolValidatesAndExecutes() {
        FakePlayerActions actions = new FakePlayerActions();
        PlayerMoveToTool tool = new PlayerMoveToTool(actions);
        assertEquals("player.move_to", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.requiresConfirmation());
        assertTrue(tool.mutating());
        JsonObject a = args("{\"pos\":{\"x\":1,\"y\":65,\"z\":2},\"maxDistance\":16}");
        assertTrue(tool.preview(a).contains("(1,65,2)"));
        ToolResult result = tool.execute(a, ToolContext.none());
        assertTrue(result.ok(), result.error());
        assertEquals(new BlockPos(1, 65, 2), actions.movePos);
        assertEquals(16, actions.maxDistance);
        assertFalse(tool.execute(args("{\"pos\":{\"x\":1,\"y\":65,\"z\":2},\"maxDistance\":999}"),
                ToolContext.none()).ok());
        assertFalse(tool.execute(new JsonObject(), ToolContext.none()).ok());
        ToolResult cancelled = tool.execute(a, new ToolContext(() -> true, new ActionController()));
        assertFalse(cancelled.ok());
        assertTrue(cancelled.error().toLowerCase().contains("cancel"));
    }

    @Test
    void lookAtAndRotateToolsWork() {
        FakePlayerActions actions = new FakePlayerActions();
        PlayerLookAtTool look = new PlayerLookAtTool(actions);
        assertEquals("player.look_at", look.name());
        assertEquals(PermissionLevel.PLAY, look.permission());
        ToolResult r = look.execute(args("{\"pos\":{\"x\":3,\"y\":4,\"z\":5}}"), ToolContext.none());
        assertTrue(r.ok(), r.error());
        assertEquals(null, actions.entityId);
        assertTrue(look.execute(args("{\"x\":1.5,\"y\":2.5,\"z\":3.5}"), ToolContext.none()).ok());
        assertEquals(1.5, actions.lookX);
        assertTrue(look.execute(args("{\"entityId\":42}"), ToolContext.none()).ok());
        assertEquals(42, actions.entityId);
        assertFalse(look.execute(args("{\"entityId\":42,\"x\":1,\"y\":2,\"z\":3}"), ToolContext.none()).ok());

        PlayerRotateTool rotate = new PlayerRotateTool(actions);
        assertEquals("player.rotate", rotate.name());
        assertTrue(rotate.execute(args("{\"yaw\":90}"), ToolContext.none()).ok());
        assertEquals(90f, actions.yaw);
        assertTrue(rotate.execute(args("{\"pitch\":-30}"), ToolContext.none()).ok());
        assertEquals(-30f, actions.pitch);
        assertFalse(rotate.execute(new JsonObject(), ToolContext.none()).ok());
        assertFalse(rotate.execute(args("{\"pitch\":99}"), ToolContext.none()).ok());
    }
}
