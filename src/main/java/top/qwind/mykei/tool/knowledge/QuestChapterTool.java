package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Optional;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class QuestChapterTool implements KeiTool {
    private final KnowledgeBase knowledge;

    public QuestChapterTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "quests.chapter";
    }

    @Override
    public String description() {
        return "Read a FTB Quests chapter by filename, group or title. Returns quests in order with description, tasks, rewards and dependencies; supports limit/offset paging.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject query = new JsonObject();
        query.addProperty("type", "string");
        query.addProperty("description", "Chapter filename (e.g. genesis), ID, group or title");
        properties.add("query", query);
        JsonObject limit = new JsonObject();
        limit.addProperty("type", "integer");
        limit.addProperty("minimum", 1);
        limit.addProperty("maximum", 50);
        limit.addProperty("default", 8);
        properties.add("limit", limit);
        JsonObject offset = new JsonObject();
        offset.addProperty("type", "integer");
        offset.addProperty("minimum", 0);
        offset.addProperty("default", 0);
        properties.add("offset", offset);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("query");
        schema.add("required", required);
        return schema;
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
            int limit = Math.max(1, Math.min(50, ToolSupport.intArg(args, "limit", 8)));
            int offset = Math.max(0, ToolSupport.intArg(args, "offset", 0));
            Optional<JsonObject> chapter = knowledge.questChapter(query, limit, offset);
            if (chapter.isEmpty()) {
                return ToolResult.error("Quest chapter not found: " + query);
            }
            JsonObject data = new JsonObject();
            data.add("chapter", chapter.get());
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
