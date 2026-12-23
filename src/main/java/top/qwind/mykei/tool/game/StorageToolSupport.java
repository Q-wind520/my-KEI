package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.tool.ToolSupport;

final class StorageToolSupport {
    private StorageToolSupport() {
    }

    static JsonObject schema(String... required) {
        JsonObject schema = ToolSupport.objectSchema();
        schema.add("properties", new JsonObject());
        JsonArray fields = new JsonArray();
        for (String field : required) {
            fields.add(field);
        }
        if (required.length > 0) {
            schema.add("required", fields);
        }
        return schema;
    }

    static JsonObject stringProperty(String description) {
        JsonObject property = new JsonObject();
        property.addProperty("type", "string");
        property.addProperty("description", description);
        return property;
    }

    static JsonObject intProperty(String description, int min, int max, int defaultValue) {
        JsonObject property = new JsonObject();
        property.addProperty("type", "integer");
        property.addProperty("description", description);
        if (min != Integer.MIN_VALUE) {
            property.addProperty("minimum", min);
        }
        if (max != Integer.MAX_VALUE) {
            property.addProperty("maximum", max);
        }
        if (defaultValue != Integer.MIN_VALUE) {
            property.addProperty("default", defaultValue);
        }
        return property;
    }

    static String storage(JsonObject args) {
        return ActionArgs.requiredString(args, "storage", 256).trim();
    }
}
