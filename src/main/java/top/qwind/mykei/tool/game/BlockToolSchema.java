package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.tool.ToolSupport;

final class BlockToolSchema {
    private BlockToolSchema() {
    }

    static JsonObject posProperty() {
        JsonObject pos = new JsonObject();
        pos.addProperty("type", "object");
        pos.addProperty("description", "Target block coordinates {x,y,z}");
        JsonObject properties = new JsonObject();
        for (String axis : new String[]{"x", "y", "z"}) {
            JsonObject value = new JsonObject();
            value.addProperty("type", "integer");
            properties.add(axis, value);
        }
        pos.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("x");
        required.add("y");
        required.add("z");
        pos.add("required", required);
        return pos;
    }

    static JsonObject blockUseSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        properties.add("pos", posProperty());
        JsonObject face = new JsonObject();
        face.addProperty("type", "string");
        face.addProperty("description", "Block face: up, down, north, south, east, west; omit to auto-pick visible face");
        properties.add("face", face);
        JsonObject hand = new JsonObject();
        hand.addProperty("type", "string");
        hand.addProperty("description", "main (default) or offhand");
        properties.add("hand", hand);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("pos");
        schema.add("required", required);
        return schema;
    }

    static JsonObject blockMineSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        properties.add("pos", posProperty());
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("pos");
        schema.add("required", required);
        return schema;
    }
}
