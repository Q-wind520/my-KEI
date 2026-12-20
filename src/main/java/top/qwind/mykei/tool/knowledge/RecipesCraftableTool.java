package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class RecipesCraftableTool implements KeiTool {
    private final KnowledgeBase knowledge;

    public RecipesCraftableTool(KnowledgeBase knowledge) {
        this.knowledge = knowledge;
    }

    @Override
    public String name() {
        return "recipes.craftable";
    }

    @Override
    public String description() {
        return "List recipes the player can currently craft with the items in their inventory.";
    }

    @Override
    public JsonObject inputSchema() {
        return KnowledgeSchemas.limitOnlySchema(10, 50);
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            int limit = Math.max(1, Math.min(50, ToolSupport.intArg(args, "limit", 10)));
            JsonArray recipes = new JsonArray();
            for (JsonObject recipe : knowledge.craftable(limit)) {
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
