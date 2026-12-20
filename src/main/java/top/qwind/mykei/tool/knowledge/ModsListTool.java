package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ModsListTool implements KeiTool {
    private final KnowledgeBase knowledge;

    public ModsListTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "mods.list";
    }

    @Override
    public String description() {
        return "List or search loaded mods (mod id, display name, version, description). Query may be empty to list all.";
    }

    @Override
    public JsonObject inputSchema() {
        return KnowledgeSchemas.querySchema(20, 100, false);
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            String query = ToolSupport.stringArg(args, "query", "").trim();
            int limit = Math.max(1, Math.min(100, ToolSupport.intArg(args, "limit", 20)));
            JsonArray mods = new JsonArray();
            for (JsonObject mod : knowledge.mods(query, limit)) {
                mods.add(mod);
            }
            JsonObject data = new JsonObject();
            data.add("mods", mods);
            data.addProperty("count", mods.size());
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
