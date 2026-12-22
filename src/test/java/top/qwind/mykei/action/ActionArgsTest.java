package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

class ActionArgsTest {
    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void parsesBlockPosObject() {
        assertEquals(new BlockPos(1, 64, -3), ActionArgs.pos(json("{\"pos\":{\"x\":1,\"y\":64,\"z\":-3}}"), "pos"));
        IllegalArgumentException missing = assertThrows(IllegalArgumentException.class,
                () -> ActionArgs.pos(json("{}"), "pos"));
        assertTrue(missing.getMessage().contains("'pos'"));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.pos(json("{\"pos\":1}"), "pos"));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.pos(json("{\"pos\":{\"x\":1,\"y\":2}}"), "pos"));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.pos(json("{\"pos\":{\"x\":1.5,\"y\":2,\"z\":3}}"), "pos"));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.pos(json("{\"pos\":{\"x\":\"1\",\"y\":2,\"z\":3}}"), "pos"));
    }

    @Test
    void parsesDirectionsAndHands() {
        assertEquals(Direction.UP, ActionArgs.direction(json("{\"face\":\"UP\"}"), "face", null));
        assertEquals(Direction.NORTH, ActionArgs.direction(json("{\"face\":\"north\"}"), "face", null));
        assertEquals(Direction.WEST, ActionArgs.direction(json("{}"), "face", Direction.WEST));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.direction(json("{\"face\":\"sideways\"}"), "face", null));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.direction(json("{\"face\":1}"), "face", null));
        assertEquals(InteractionHand.MAIN_HAND, ActionArgs.hand(json("{}")));
        assertEquals(InteractionHand.OFF_HAND, ActionArgs.hand(json("{\"hand\":\"offhand\"}")));
        assertEquals(InteractionHand.MAIN_HAND, ActionArgs.hand(json("{\"hand\":\"MAIN\"}")));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.hand(json("{\"hand\":\"left\"}")));
    }

    @Test
    void parsesIntsAndStringsWithBounds() {
        assertEquals(5, ActionArgs.intInRange(json("{}"), "n", 1, 10, 5));
        assertEquals(3, ActionArgs.intInRange(json("{\"n\":3}"), "n", 1, 10, 5));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.intInRange(json("{\"n\":0}"), "n", 1, 10, 5));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.intInRange(json("{\"n\":1.5}"), "n", 1, 10, 5));
        assertEquals(7, ActionArgs.requiredInt(json("{\"n\":7}"), "n", 1, 10));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.requiredInt(json("{}"), "n", 1, 10));
        assertEquals("hello", ActionArgs.requiredString(json("{\"name\":\"hello\"}"), "name", 10));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.requiredString(json("{}"), "name", 10));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.requiredString(json("{\"name\":\"  \"}"), "name", 10));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.requiredString(json("{\"name\":\"12345678901\"}"), "name", 10));
        assertThrows(IllegalArgumentException.class, () -> ActionArgs.requiredString(json("{\"name\":1}"), "name", 10));
    }
}
