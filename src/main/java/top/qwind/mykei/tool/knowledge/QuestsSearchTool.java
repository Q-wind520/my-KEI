package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class QuestsSearchTool implements KeiTool {
    private final KnowledgeBase knowledge;

    public QuestsSearchTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "quests.search";
    }

    @Override
    public String description() {
        return "Search parsed FTB Quests quests by title, description, task, reward or chapter keyword. Returns structured quests with chapter, description, tasks, rewards and dependencies.";
    }

    @Override
    public JsonObject inputSchema() {
        return KnowledgeSchemas.querySchema(5, 20, true);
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
            int limit = Math.max(1, Math.min(20, ToolSupport.intArg(args, "limit", 5)));
            JsonArray quests = new JsonArray();
            for (JsonObject quest : knowledge.quests(query, limit)) {
                quests.add(quest);
            }
            JsonObject data = new JsonObject();
            data.add("quests", quests);
            data.addProperty("count", quests.size());
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
