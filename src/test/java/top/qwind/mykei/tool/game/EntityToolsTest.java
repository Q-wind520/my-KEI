package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;
import top.qwind.mykei.action.ActionController;
import top.qwind.mykei.action.EntityActions;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;

class EntityToolsTest {
    private static final class FakeActions implements EntityActions {
        final List<String> calls = new ArrayList<>();
        JsonObject result = new JsonObject();
        Exception failure;

        @Override public JsonObject interact(int entityId, InteractionHand hand) throws Exception {
            calls.add("interact:" + entityId + ":" + hand);
            if (failure != null) throw failure;
            return result;
        }

        @Override public JsonObject attack(int entityId, InteractionHand hand) throws Exception {
            calls.add("attack:" + entityId + ":" + hand);
            if (failure != null) throw failure;
            return result;
        }
    }

    private static JsonObject args(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void entityInteractMetadataValidationAndDelegation() throws Exception {
        FakeActions actions = new FakeActions();
        actions.result.addProperty("result", "SUCCESS");
        EntityInteractTool tool = new EntityInteractTool(actions);
        assertEquals("entity.interact", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.requiresConfirmation());
        assertTrue(tool.mutating());
        assertTrue(tool.inputSchema().getAsJsonObject("properties").has("entityId"));
        assertEquals("Interact with entity #42 (main)", tool.preview(args("{\"entityId\":42}")));
        assertEquals("Interact with entity #42 (offhand)", tool.preview(args("{\"entityId\":42,\"hand\":\"offhand\"}")));
        ToolResult ok = tool.execute(args("{\"entityId\":42,\"hand\":\"offhand\"}"), ToolContext.none());
        assertTrue(ok.ok());
        assertSame(actions.result, ok.data());
        assertEquals(List.of("interact:42:OFF_HAND"), actions.calls);
        assertFalse(tool.execute(args("{}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"entityId\":\"42\"}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"entityId\":1.5}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"entityId\":1,\"hand\":\"left\"}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"entityId\":42}"), new ToolContext(() -> true, new ActionController())).ok());
        assertEquals(1, actions.calls.size());
        actions.failure = new IllegalStateException("Entity not found");
        ToolResult failed = tool.execute(args("{\"entityId\":42}"), ToolContext.none());
        assertFalse(failed.ok());
        assertTrue(failed.error().contains("not found"));
    }

    @Test
    void entityAttackMetadataValidationAndDelegation() throws Exception {
        FakeActions actions = new FakeActions();
        actions.result = args("{\"result\":\"attacked\"}");
        EntityAttackTool tool = new EntityAttackTool(actions);
        assertEquals("entity.attack", tool.name());
        assertEquals(PermissionLevel.PLAY, tool.permission());
        assertTrue(tool.mutating());
        assertEquals("Attack entity #7", tool.preview(args("{\"entityId\":7}")));
        assertTrue(tool.execute(args("{\"entityId\":7}"), ToolContext.none()).ok());
        assertEquals(List.of("attack:7:MAIN_HAND"), actions.calls);
        assertFalse(tool.execute(args("{\"entityId\":-1}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{}"), ToolContext.none()).ok());
        assertFalse(tool.execute(args("{\"entityId\":7}"), new ToolContext(() -> true, new ActionController())).ok());
        assertEquals(1, actions.calls.size());
    }
}
