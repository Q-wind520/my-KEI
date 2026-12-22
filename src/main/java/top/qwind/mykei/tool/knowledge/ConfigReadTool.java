package top.qwind.mykei.tool.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import top.qwind.mykei.knowledge.FileTools;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ConfigReadTool implements KeiTool {
    private final Path configDir;
    private final Supplier<String> apiKey;

    public ConfigReadTool(Path configDir, String apiKey) {
        this(configDir, () -> apiKey == null ? "" : apiKey);
    }

    public ConfigReadTool(Path configDir, Supplier<String> apiKey) {
        this.configDir = configDir;
        this.apiKey = apiKey == null ? () -> "" : apiKey;
    }

    @Override
    public String name() {
        return "config.read";
    }

    @Override
    public String description() {
        return "List config files or read one config file inside the instance config directory. Paths are jailed to config/ and secrets are redacted.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject path = new JsonObject();
        path.addProperty("type", "string");
        path.addProperty("description", "Relative path under config/; omit to list config files");
        properties.add("path", path);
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
            String path = ToolSupport.stringArg(args, "path", "").trim();
            if (path.isEmpty()) {
                if (configDir == null || !Files.isDirectory(configDir)) {
                    return ToolResult.error("Config directory not found");
                }
                JsonArray files = new JsonArray();
                try (Stream<Path> stream = Files.list(configDir)) {
                    List<Path> sorted = stream.filter(Files::isRegularFile)
                            .filter(p -> !p.getFileName().toString().endsWith(".tmp"))
                            .sorted()
                            .toList();
                    for (Path file : sorted) {
                        if (files.size() >= 200) {
                            break;
                        }
                        files.add(file.getFileName().toString());
                    }
                }
                JsonObject data = new JsonObject();
                data.add("files", files);
                return ToolResult.ok(data);
            }
            if (configDir == null) {
                return ToolResult.error("Config directory not found");
            }
            Path file = FileTools.safeResolve(configDir, path);
            if (!Files.isRegularFile(file)) {
                return ToolResult.error("Config file not found: " + path);
            }
            String content = FileTools.readLimited(file, 20000);
            String liveKey = apiKey.get();
            content = FileTools.redactConfigText(content, liveKey == null ? "" : liveKey);
            JsonObject data = new JsonObject();
            data.addProperty("path", path);
            data.addProperty("content", content);
            return ToolResult.ok(data);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
