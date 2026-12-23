package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class RecipesLookupTool implements KeiTool {
    private final KnowledgeBase knowledge;

    public RecipesLookupTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "recipes.lookup";
    }

    @Override
    public String description() {
        return "Find recipes that produce an item (how to craft/obtain it). Query by item name or ID. "
                + "Each ingredients slot lists up to 4 example alternatives and ingredientAlternativeCounts "
                + "reports how many items are accepted for that slot; ingredientsNote explains when capped.";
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
            JsonArray recipes = new JsonArray();
            for (JsonObject recipe : knowledge.recipeLookup(query, limit)) {
                recipes.add(recipe);
            }
            JsonObject data = new JsonObject();
            data.add("recipes", recipes);
            data.addProperty("count", recipes.size());
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
