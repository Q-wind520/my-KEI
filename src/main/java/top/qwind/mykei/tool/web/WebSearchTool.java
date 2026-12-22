package top.qwind.mykei.tool.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;
import top.qwind.mykei.web.SearchResult;
import top.qwind.mykei.web.WebSearchClient;

public final class WebSearchTool implements KeiTool {
    private final WebSearchClient client;
    private final String urlTemplate;
    private final int maxResults;

    public WebSearchTool(WebSearchClient client, String urlTemplate, int maxResults) {
        this.client = client;
        this.urlTemplate = urlTemplate;
        this.maxResults = Math.max(1, Math.min(10, maxResults));
    }

    @Override
    public String name() {
        return "web.search";
    }

    @Override
    public String description() {
        return "Search the web for information the local knowledge tools cannot answer. Requires explicit user confirmation before any network request.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject query = new JsonObject();
        query.addProperty("type", "string");
        query.addProperty("description", "Web search query");
        properties.add("query", query);
        JsonObject limit = new JsonObject();
        limit.addProperty("type", "integer");
        limit.addProperty("minimum", 1);
        limit.addProperty("maximum", maxResults);
        limit.addProperty("default", maxResults);
        properties.add("limit", limit);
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
    public boolean requiresConfirmation() {
        return true;
    }

    @Override
    public boolean alwaysConfirm() {
        return true;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            String query = ToolSupport.stringArg(args, "query", "").trim();
            if (query.isEmpty()) {
                return ToolResult.error("query is required");
            }
            int limit = Math.max(1, Math.min(maxResults, ToolSupport.intArg(args, "limit", maxResults)));
            List<SearchResult> results = client.search(urlTemplate, query, limit);
            JsonArray array = new JsonArray();
            for (SearchResult result : results) {
                JsonObject object = new JsonObject();
                object.addProperty("title", result.title());
                object.addProperty("url", result.url());
                object.addProperty("snippet", result.snippet());
                array.add(object);
            }
            JsonObject data = new JsonObject();
            data.add("results", array);
            data.addProperty("count", array.size());
            data.addProperty("query", query);
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
