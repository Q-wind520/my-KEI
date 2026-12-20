package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.tool.ToolSupport;

final class KnowledgeSchemas {
    private KnowledgeSchemas() {
    }

    static JsonObject querySchema(int defaultLimit, int maxLimit, boolean queryRequired) {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject query = new JsonObject();
        query.addProperty("type", "string");
        query.addProperty("description", queryRequired ? "Search query" : "Optional search query");
        properties.add("query", query);
        JsonObject limit = new JsonObject();
        limit.addProperty("type", "integer");
        limit.addProperty("minimum", 1);
        limit.addProperty("maximum", maxLimit);
        limit.addProperty("default", defaultLimit);
        properties.add("limit", limit);
        schema.add("properties", properties);
        if (queryRequired) {
            JsonArray required = new JsonArray();
            required.add("query");
            schema.add("required", required);
        }
        return schema;
    }

    static JsonObject limitOnlySchema(int defaultLimit, int maxLimit) {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject limit = new JsonObject();
        limit.addProperty("type", "integer");
        limit.addProperty("minimum", 1);
        limit.addProperty("maximum", maxLimit);
        limit.addProperty("default", defaultLimit);
        properties.add("limit", limit);
        schema.add("properties", properties);
        return schema;
    }
}
