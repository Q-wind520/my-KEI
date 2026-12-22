package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.List;
import com.google.gson.JsonParseException;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class ScreenScreenshotTool implements KeiTool {
    private final GameQueries queries;

    public ScreenScreenshotTool(GameQueries queries) {
        this.queries = queries;
    }

    @Override
    public String name() {
        return "screen.screenshot";
    }

    @Override
    public String description() {
        return "Capture what the player currently sees and attach the image to the conversation. Default captures the game view (world + HUD, all screens excluded). With include_screen=true and a non-KEI screen open, captures that screen (slots/buttons) for GUI fallback; refuses to capture KEI OS itself. Returns image metadata.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject include = new JsonObject();
        include.addProperty("type", "boolean");
        include.addProperty("description", "Capture the currently open non-KEI screen for GUI fallback (default false: world + HUD only)");
        properties.add("include_screen", include);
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
            boolean includeScreen = ToolSupport.boolArg(args, "include_screen", false);
            GameQueries.ScreenshotResult result = queries.screenshot(includeScreen);
            List<Path> images = result.imagePath() == null ? List.of() : List.of(result.imagePath());
            return ToolResult.ok(result.data(), images);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
