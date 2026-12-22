package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.tool.ToolSupport;

final class InputToolSchema {
    private InputToolSchema() {
    }

    private static JsonObject intProp(String description) {
        JsonObject p = new JsonObject();
        p.addProperty("type", "integer");
        p.addProperty("description", description);
        return p;
    }

    private static JsonObject schema(String... required) {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        schema.add("properties", properties);
        JsonArray req = new JsonArray();
        for (String field : required) req.add(field);
        if (required.length > 0) schema.add("required", req);
        return schema;
    }

    static JsonObject moveSchema() {
        JsonObject schema = schema("x", "y");
        JsonObject p = schema.getAsJsonObject("properties");
        p.add("x", intProp("Screen x coordinate"));
        p.add("y", intProp("Screen y coordinate"));
        return schema;
    }

    static JsonObject clickSchema() {
        JsonObject schema = schema("x", "y");
        JsonObject p = schema.getAsJsonObject("properties");
        p.add("x", intProp("Screen x coordinate"));
        p.add("y", intProp("Screen y coordinate"));
        JsonObject button = new JsonObject();
        button.addProperty("type", "string");
        button.addProperty("description", "left (default), right or middle");
        p.add("button", button);
        return schema;
    }

    static JsonObject keySchema() {
        JsonObject schema = schema("key");
        JsonObject p = schema.getAsJsonObject("properties");
        JsonObject key = new JsonObject();
        key.addProperty("type", "string");
        key.addProperty("description", "Key name: escape, enter, tab, space, letters/digits, f1-f12 or key.keyboard.<name>");
        p.add("key", key);
        JsonObject action = new JsonObject();
        action.addProperty("type", "string");
        action.addProperty("description", "tap (default), press or release");
        p.add("action", action);
        p.add("modifiers", intProp("Optional modifier bitmask"));
        return schema;
    }

    static JsonObject scrollSchema() {
        JsonObject schema = schema("x", "y", "delta");
        JsonObject p = schema.getAsJsonObject("properties");
        p.add("x", intProp("Screen x coordinate"));
        p.add("y", intProp("Screen y coordinate"));
        JsonObject delta = new JsonObject();
        delta.addProperty("type", "number");
        delta.addProperty("description", "Scroll delta (positive up, negative down)");
        p.add("delta", delta);
        return schema;
    }

    static JsonObject textSchema() {
        JsonObject schema = schema("text");
        JsonObject p = schema.getAsJsonObject("properties");
        JsonObject text = new JsonObject();
        text.addProperty("type", "string");
        text.addProperty("description", "Text to type (1-256 chars)");
        p.add("text", text);
        return schema;
    }
}
