package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import top.qwind.mykei.config.SecretRedactor;
import top.qwind.mykei.knowledge.FileTools;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class LogsSearchTool implements KeiTool {
    private final Path logFile;
    private final List<String> secrets;

    public LogsSearchTool(Path logFile, String... secrets) {
        this.logFile = logFile;
        this.secrets = secrets == null ? List.of() : Arrays.stream(secrets)
                .filter(s -> s != null && !s.isEmpty()).toList();
    }

    @Override
    public String name() {
        return "logs.search";
    }

    @Override
    public String description() {
        return "Search the current game log for a case-insensitive keyword; returns the latest matching lines (redacted).";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = KnowledgeSchemas.querySchema(20, 100, true);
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
            int limit = Math.max(1, Math.min(100, ToolSupport.intArg(args, "limit", 20)));
            List<String> matches = FileTools.search(logFile, query, limit);
            List<String> redacted = new ArrayList<>();
            for (String line : matches) {
                redacted.add(SecretRedactor.redactAll(line, secrets));
            }
            JsonArray array = new JsonArray();
            redacted.forEach(array::add);
            JsonObject data = new JsonObject();
            data.add("matches", array);
            data.addProperty("count", array.size());
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
