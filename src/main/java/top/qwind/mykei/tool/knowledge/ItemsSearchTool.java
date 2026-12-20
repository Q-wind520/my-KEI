package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ItemsSearchTool implements KeiTool {
    private final KnowledgeBase knowledge;

    public ItemsSearchTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "items.search";
    }

    @Override
    public String description() {
        return "Search registered items by localized name (Chinese/English), item ID or tag. Returns concise item entries.";
    }

    @Override
    public JsonObject inputSchema() {
        return KnowledgeSchemas.querySchema(10, 50, true);
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            String query = ToolSupport.stringArg(args, "query", "").trim();
            if (query.isEmpty()) {
                return ToolResult.error("query is required");
            }
            int limit = Math.max(1, Math.min(50, ToolSupport.intArg(args, "limit", 10)));
            JsonArray items = new JsonArray();
            for (JsonObject item : knowledge.searchItems(query, limit)) {
                items.add(item);
            }
            JsonObject data = new JsonObject();
            data.add("items", items);
            data.addProperty("count", items.size());
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
