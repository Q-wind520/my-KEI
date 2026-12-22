package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.tool.ToolSupport;

final class EntityToolSchema {
    private EntityToolSchema() {
    }

    static JsonObject schema(boolean includeHandDescription) {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject entityId = new JsonObject();
        entityId.addProperty("type", "integer");
        entityId.addProperty("description", "Entity id from world.scan results");
        properties.add("entityId", entityId);
        JsonObject hand = new JsonObject();
        hand.addProperty("type", "string");
        hand.addProperty("description", includeHandDescription ? "main (default) or offhand" : "main (default) or offhand");
        properties.add("hand", hand);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("entityId");
        schema.add("required", required);
        return schema;
    }
}
