package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import top.qwind.mykei.config.SecretRedactor;
import top.qwind.mykei.knowledge.FileTools;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class LogsTailTool implements KeiTool {
    private final Path logFile;
    private final List<String> secrets;
    private final Supplier<String> liveSecret;

    public LogsTailTool(Path logFile, String... secrets) {
        this(logFile, () -> "", secrets);
    }

    public LogsTailTool(Path logFile, Supplier<String> liveSecret, String... secrets) {
        this.logFile = logFile;
        this.liveSecret = liveSecret == null ? () -> "" : liveSecret;
        this.secrets = secrets == null ? List.of() : Arrays.stream(secrets)
                .filter(s -> s != null && !s.isEmpty()).toList();
    }

    private List<String> currentSecrets() {
        String live = liveSecret.get();
        if (live == null || live.isEmpty() || secrets.contains(live)) {
            return secrets;
        }
        List<String> combined = new java.util.ArrayList<>(secrets);
        combined.add(live);
        return combined;
    }

    @Override
    public String name() {
        return "logs.tail";
    }

    @Override
    public String description() {
        return "Read the last lines of the current game log (redacted for API keys/secrets).";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject lines = new JsonObject();
        lines.addProperty("type", "integer");
        lines.addProperty("minimum", 1);
        lines.addProperty("maximum", 200);
        lines.addProperty("default", 40);
        properties.add("lines", lines);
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
            int lines = Math.max(1, Math.min(200, ToolSupport.intArg(args, "lines", 40)));
            String text = SecretRedactor.redactAll(FileTools.tail(logFile, lines, 20000), currentSecrets());
            JsonObject data = new JsonObject();
            data.addProperty("lines", text);
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
