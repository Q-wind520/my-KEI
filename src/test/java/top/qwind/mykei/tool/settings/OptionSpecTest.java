package top.qwind.mykei.tool.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.List;
import org.junit.jupiter.api.Test;

class OptionSpecTest {
    private static OptionSpec spec(String key, OptionSpec.OptionType type, List<String> values, Double min, Double max) {
        return new OptionSpec(key, "video", type, values, min, max, "live", "desc");
    }

    @Test
    void validatesIntegersWithInclusiveBounds() {
        OptionSpec s = spec("renderDistance", OptionSpec.OptionType.INT, null, 2.0, 32.0);
        assertEquals(2, OptionSpec.validate(s, new JsonPrimitive(2)).getAsInt());
        assertEquals(32, OptionSpec.validate(s, new JsonPrimitive(32)).getAsInt());
        IllegalArgumentException low = assertThrows(IllegalArgumentException.class,
                () -> OptionSpec.validate(s, new JsonPrimitive(1)));
        assertTrue(low.getMessage().contains("renderDistance"));
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(s, new JsonPrimitive(33)));
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(s, new JsonPrimitive(2.5)));
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(s, new JsonPrimitive("2")));
    }

    @Test
    void validatesDoublesBooleansStrings() {
        OptionSpec d = spec("gamma", OptionSpec.OptionType.DOUBLE, null, 0.0, 1.0);
        assertEquals(0.5, OptionSpec.validate(d, new JsonPrimitive(0.5)).getAsDouble(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(d, new JsonPrimitive(1.5)));
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(d, new JsonPrimitive("x")));
        OptionSpec b = spec("autoJump", OptionSpec.OptionType.BOOL, null, null, null);
        assertTrue(OptionSpec.validate(b, new JsonPrimitive(true)).getAsBoolean());
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(b, new JsonPrimitive("true")));
        OptionSpec str = spec("language", OptionSpec.OptionType.STRING, null, null, null);
        assertEquals("zh_cn", OptionSpec.validate(str, new JsonPrimitive("zh_cn")).getAsString());
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(str, new JsonPrimitive(1)));
    }

    @Test
    void validatesEnumIgnoringCaseAndReturnsCanonicalValue() {
        OptionSpec e = spec("graphicsMode", OptionSpec.OptionType.ENUM,
                List.of("FAST", "FANCY", "FABULOUS"), null, null);
        assertEquals("FANCY", OptionSpec.validate(e, new JsonPrimitive("fancy")).getAsString());
        IllegalArgumentException err = assertThrows(IllegalArgumentException.class,
                () -> OptionSpec.validate(e, new JsonPrimitive("ultra")));
        assertTrue(err.getMessage().contains("graphicsMode"));
        assertTrue(err.getMessage().contains("FAST"));
    }

    @Test
    void validatesKeybindFormats() {
        OptionSpec k = spec("key.forward", OptionSpec.OptionType.KEYBIND, null, null, null);
        assertEquals("key.keyboard.w", OptionSpec.validate(k, new JsonPrimitive("KEY.KEYBOARD.W")).getAsString());
        assertEquals("key.mouse.left", OptionSpec.validate(k, new JsonPrimitive("key.mouse.left")).getAsString());
        assertEquals("none", OptionSpec.validate(k, new JsonPrimitive("NONE")).getAsString());
        IllegalArgumentException err = assertThrows(IllegalArgumentException.class,
                () -> OptionSpec.validate(k, new JsonPrimitive("keyboard.w")));
        assertTrue(err.getMessage().contains("key.forward"));
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(k, new JsonPrimitive("key.keyboard.")));
        assertThrows(IllegalArgumentException.class, () -> OptionSpec.validate(k, new JsonPrimitive("")));
    }
}
