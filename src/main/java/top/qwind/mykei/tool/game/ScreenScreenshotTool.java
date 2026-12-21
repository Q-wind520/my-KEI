package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.List;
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
        return "Capture what the player currently sees: takes a screenshot of the game view (world + HUD, excluding the KEI OS overlay) and attaches the image to the conversation so you can describe visible blocks, structures, biomes, mobs or UI state. Returns image metadata.";
    }

    @Override
    public JsonObject inputSchema() {
        return ToolSupport.objectSchema();
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.OBSERVE;
    }

    @Override
    public ToolResult execute(JsonObject args) {
        try {
            GameQueries.ScreenshotResult result = queries.screenshot();
            List<Path> images = result.imagePath() == null ? List.of() : List.of(result.imagePath());
            return ToolResult.ok(result.data(), images);
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
