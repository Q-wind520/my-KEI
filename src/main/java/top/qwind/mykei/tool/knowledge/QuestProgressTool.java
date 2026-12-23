package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class QuestProgressTool implements KeiTool {
    private static final Set<String> FILTERS = Set.of("all", "completed", "in_progress", "not_started", "unclaimed");

    private final KnowledgeBase knowledge;

    public QuestProgressTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "quests.progress";
    }

    @Override
    public String description() {
        return "Read the player's current quest book progress from the active quest provider "
                + "(FTB Quests on supported packs): completed, in-progress and not-started counts, "
                + "quest completion percentage/timestamps, unclaimed reward flags, optional chapter filter, "
                + "and the currently viewed quest when the quest book screen is open. Read-only; returns "
                + "progressAvailable=false when no supported quest mod is loaded or data is not synchronized.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject chapter = new JsonObject();
        chapter.addProperty("type", "string");
        chapter.addProperty("description", "Optional chapter filename, id, group or title filter");
        properties.add("chapter", chapter);
        JsonObject filter = new JsonObject();
        filter.addProperty("type", "string");
        filter.addProperty("description", "Optional status filter (default all)");
        JsonArray filterValues = new JsonArray();
        filterValues.add("all");
        filterValues.add("completed");
        filterValues.add("in_progress");
        filterValues.add("not_started");
        filterValues.add("unclaimed");
        filter.add("enum", filterValues);
        properties.add("filter", filter);
        JsonObject limit = new JsonObject();
        limit.addProperty("type", "integer");
        limit.addProperty("minimum", 1);
        limit.addProperty("maximum", 100);
        limit.addProperty("default", 30);
        properties.add("limit", limit);
        JsonObject offset = new JsonObject();
        offset.addProperty("type", "integer");
        offset.addProperty("minimum", 0);
        offset.addProperty("default", 0);
        properties.add("offset", offset);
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
            String chapter = ToolSupport.stringArg(args, "chapter", "").trim();
            String filter = ToolSupport.stringArg(args, "filter", "all").trim().toLowerCase(Locale.ROOT);
            if (filter.isEmpty()) {
                filter = "all";
            }
            if (!FILTERS.contains(filter)) {
                return ToolResult.error("filter must be one of " + String.join(", ", FILTERS));
            }
            int limit = Math.max(1, Math.min(100, ToolSupport.intArg(args, "limit", 30)));
            int offset = Math.max(0, ToolSupport.intArg(args, "offset", 0));
            Optional<JsonObject> result = knowledge.questProgress(chapter, filter, limit, offset);
            if (result.isEmpty()) {
                return ToolResult.error("Quest progress data not found"
                        + (chapter.isEmpty() ? "" : ": " + chapter));
            }
            return ToolResult.ok(result.get());
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
