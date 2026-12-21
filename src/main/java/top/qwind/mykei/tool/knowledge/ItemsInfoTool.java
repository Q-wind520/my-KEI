package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonObject;
import java.util.Optional;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ItemsInfoTool implements KeiTool {
    private final KnowledgeBase knowledge;

    public ItemsInfoTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "items.info";
    }

    @Override
    public String description() {
        return "Get detailed info for one item by item ID or name: localized names, mod ID/name, tags, max stack size and item tooltip lines (usage hints).";
    }

    @Override
    public JsonObject inputSchema() {
        return KnowledgeSchemas.querySchema(1, 1, true);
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
            Optional<JsonObject> info = knowledge.itemInfo(query);
            if (info.isEmpty()) {
                return ToolResult.error("Item not found: " + query);
            }
            JsonObject data = new JsonObject();
            data.add("item", info.get());
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
