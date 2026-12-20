package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class WorldScanTool implements KeiTool {
    private final GameQueries queries;

    public WorldScanTool(GameQueries queries) {
        this.queries = queries;
    }

    @Override
    public String name() {
        return "world.scan";
    }

    @Override
    public String description() {
        return "Scan nearby blocks around the player (radius 1-16, default 8), optionally filter by block id/name and include nearby entities.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject radius = new JsonObject();
        radius.addProperty("type", "integer");
        radius.addProperty("minimum", 1);
        radius.addProperty("maximum", 16);
        radius.addProperty("default", 8);
        radius.addProperty("description", "Scan radius in blocks");
        properties.add("radius", radius);
        JsonObject filter = new JsonObject();
        filter.addProperty("type", "string");
        filter.addProperty("description", "Optional block id or localized name substring filter");
        properties.add("filter", filter);
        JsonObject entities = new JsonObject();
        entities.addProperty("type", "boolean");
        entities.addProperty("default", true);
        entities.addProperty("description", "Include nearby entities");
        properties.add("includeEntities", entities);
        schema.add("properties", properties);
        return schema;
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            JsonObject normalized = args == null ? new JsonObject() : args.deepCopy();
            int radius = ToolSupport.intArg(normalized, "radius", 8);
            radius = Math.max(1, Math.min(16, radius));
            normalized.add("radius", new JsonPrimitive(radius));
            if (!normalized.has("includeEntities")) {
                normalized.addProperty("includeEntities", true);
            }
            return ToolResult.ok(queries.scanWorld(normalized));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
