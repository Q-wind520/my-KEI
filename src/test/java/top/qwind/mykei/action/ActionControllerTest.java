package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ActionControllerTest {
    @Test
    void beginTracksActiveActionAndPreview() {
        ActionController controller = new ActionController();
        assertFalse(controller.isActive());
        assertNull(controller.active());
        ActionController.ActionToken token = controller.begin("block.mine", "Mine block at (1,2,3)");
        assertTrue(controller.isActive());
        assertSame(token, controller.active());
        assertEquals("block.mine", token.toolName());
        assertEquals("Mine block at (1,2,3)", token.preview());
        assertTrue(token.startedAt() > 0);
    }

    @Test
    void cancelMarksControllerAndNextBeginResetsIt() {
        ActionController controller = new ActionController();
        ActionController.ActionToken token = controller.begin("t", "p");
        assertFalse(controller.isCancelled());
        controller.cancel();
        assertTrue(controller.isCancelled());
        controller.end(token);
        assertFalse(controller.isActive());
        controller.begin("t2", "p2");
        assertFalse(controller.isCancelled());
    }

    @Test
    void rejectsSecondActiveActionAndIgnoresWrongEndToken() {
        ActionController controller = new ActionController();
        ActionController.ActionToken first = controller.begin("a", "pa");
        assertThrows(IllegalStateException.class, () -> controller.begin("b", "pb"));
        controller.end(new ActionController.ActionToken("a", "pa", first.startedAt() + 1));
        assertTrue(controller.isActive());
        controller.end(first);
        assertFalse(controller.isActive());
    }
}
