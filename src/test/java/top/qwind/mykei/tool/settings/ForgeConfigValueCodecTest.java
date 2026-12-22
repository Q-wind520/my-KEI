package top.qwind.mykei.tool.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ForgeConfigValueCodecTest {
    @Test
    void toJsonHandlesPrimitivesEnumsListsAndNull() {
        assertEquals(new JsonPrimitive(true), MinecraftForgeConfigAccess.toJson(true));
        assertEquals(new JsonPrimitive(42), MinecraftForgeConfigAccess.toJson(42));
        assertEquals(new JsonPrimitive(42L), MinecraftForgeConfigAccess.toJson(42L));
        assertEquals(new JsonPrimitive(1.5), MinecraftForgeConfigAccess.toJson(1.5));
        assertEquals(new JsonPrimitive("x"), MinecraftForgeConfigAccess.toJson("x"));
        assertEquals(new JsonPrimitive("SECONDS"), MinecraftForgeConfigAccess.toJson(TimeUnit.SECONDS));
        JsonArray list = MinecraftForgeConfigAccess.toJson(List.of("a", "b")).getAsJsonArray();
        assertEquals(2, list.size());
        assertEquals("a", list.get(0).getAsString());
        assertTrue(MinecraftForgeConfigAccess.toJson(null).isJsonNull());
    }

    @Test
    void fromJsonConvertsByReferenceType() {
        assertEquals(true, MinecraftForgeConfigAccess.fromJson(new JsonPrimitive(true), Boolean.TRUE));
        assertEquals(12, MinecraftForgeConfigAccess.fromJson(new JsonPrimitive(12), 0));
        assertEquals(12L, MinecraftForgeConfigAccess.fromJson(new JsonPrimitive(12), 0L));
        assertEquals(1.5, MinecraftForgeConfigAccess.fromJson(new JsonPrimitive(1.5), 0.0));
        assertEquals("x", MinecraftForgeConfigAccess.fromJson(new JsonPrimitive("x"), ""));
        assertEquals(TimeUnit.MILLISECONDS, MinecraftForgeConfigAccess.fromJson(
                new JsonPrimitive("milliseconds"), TimeUnit.SECONDS));
        Object list = MinecraftForgeConfigAccess.fromJson(
                JsonParser.parseString("[\"x\",\"y\"]"), List.of("a"));
        assertEquals(List.of("x", "y"), list);
    }

    @Test
    void fromJsonRejectsWrongTypesAndUnsupportedReferences() {
        assertThrows(IllegalArgumentException.class,
                () -> MinecraftForgeConfigAccess.fromJson(new JsonPrimitive("x"), 0));
        assertThrows(IllegalArgumentException.class,
                () -> MinecraftForgeConfigAccess.fromJson(new JsonPrimitive(1.5), 0));
        assertThrows(IllegalArgumentException.class,
                () -> MinecraftForgeConfigAccess.fromJson(new JsonPrimitive("nope"), TimeUnit.SECONDS));
        assertThrows(IllegalArgumentException.class,
                () -> MinecraftForgeConfigAccess.fromJson(new JsonPrimitive(true), ""));
        assertThrows(IllegalArgumentException.class,
                () -> MinecraftForgeConfigAccess.fromJson(new JsonPrimitive("x"), new Object()));
        assertThrows(IllegalArgumentException.class,
                () -> MinecraftForgeConfigAccess.fromJson(JsonParser.parseString("{\"a\":1}"), List.of("a")));
    }

    @Test
    void configValueJsonUsesSuppliedValueAndMasksSensitive() {
        assertEquals(new JsonPrimitive(true), MinecraftForgeConfigAccess.configValueJson(() -> true, false));
        assertEquals(new JsonPrimitive("***"), MinecraftForgeConfigAccess.configValueJson(() -> "secret", true));
    }

    @Test
    void mykeiConfigIsProtectedFromForgeWrites() {
        assertTrue(MinecraftForgeConfigAccess.isProtectedConfig("mykei", "mykei-client.toml"));
        assertTrue(MinecraftForgeConfigAccess.isProtectedConfig("other", "MYKEI-CLIENT.TOML"));
        assertFalse(MinecraftForgeConfigAccess.isProtectedConfig("create", "create-client.toml"));
    }

    @Test
    void fromJsonEmptyListPreservesIntegerAndDecimalNumbers() {
        Object converted = MinecraftForgeConfigAccess.fromJson(
                JsonParser.parseString("[1, 2, 3.5, 4]"), List.of());
        assertEquals(List.of(1, 2, 3.5, 4), converted);
    }

    @Test
    void redactJsonMasksPatternSecretsInStringValues() {
        JsonArray array = new JsonArray();
        array.add("Bearer abcdef123456");
        JsonObject object = new JsonObject();
        object.addProperty("note", "password=hunter2");
        object.addProperty("safe", "basic configuration");
        object.add("list", array);
        String json = MinecraftForgeConfigAccess.redactJson(object).toString();
        assertFalse(json.contains("abcdef123456"), json);
        assertFalse(json.contains("hunter2"), json);
        assertTrue(json.contains("Bearer ***"), json);
        assertTrue(json.contains("basic configuration"), json);
    }
}
