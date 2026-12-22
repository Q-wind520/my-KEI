package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class InputSimulationStateTest {
    @Test
    void tracksPressedKeysAndButtonsAndReleasesAllIdempotently() {
        InputSimulationState state = new InputSimulationState();
        state.pressKey(65);
        state.pressKey(65);
        state.pressKey(66);
        state.pressButton(0);
        assertEquals(2, state.heldKeyCount());
        assertEquals(1, state.heldButtonCount());
        state.releaseKey(65);
        assertEquals(1, state.heldKeyCount());
        List<Integer> released = state.releaseAll();
        assertEquals(List.of(66), released);
        assertEquals(0, state.heldKeyCount());
        assertEquals(0, state.heldButtonCount());
        assertTrue(state.releaseAll().isEmpty());
    }

    @Test
    void keyNamesResolveAndRejectUnknown() {
        assertEquals(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, KeyNames.resolve("escape"));
        assertEquals(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, KeyNames.resolve("Enter"));
        assertEquals(org.lwjgl.glfw.GLFW.GLFW_KEY_E, KeyNames.resolve("e"));
        assertEquals(org.lwjgl.glfw.GLFW.GLFW_KEY_W, KeyNames.resolve("key.keyboard.w"));
        assertEquals(org.lwjgl.glfw.GLFW.GLFW_KEY_F5, KeyNames.resolve("F5"));
        assertEquals(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, KeyNames.resolve("key.keyboard.space"));
        assertEquals(300, KeyNames.resolve("300"));
        assertThrows(IllegalArgumentException.class, () -> KeyNames.resolve("notakey"));
        assertThrows(IllegalArgumentException.class, () -> KeyNames.resolve(""));
        assertThrows(IllegalArgumentException.class, () -> KeyNames.resolve(null));
    }
}
