package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class QuestChaptersTool implements KeiTool {
    private final KnowledgeBase knowledge;

    public QuestChaptersTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "quests.chapters";
    }

    @Override
    public String description() {
        return "List all FTB Quests chapters with group, order and quest count. Use this to find a chapter before reading it with quests.chapter.";
    }

    @Override
    public JsonObject inputSchema() {
        return KnowledgeSchemas.limitOnlySchema(30, 50);
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            int limit = Math.max(1, Math.min(50, ToolSupport.intArg(args, "limit", 30)));
            var chapters = knowledge.questChapters(limit);
            JsonArray array = new JsonArray();
            chapters.forEach(array::add);
            JsonObject data = new JsonObject();
            data.add("chapters", array);
            data.addProperty("count", array.size());
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
