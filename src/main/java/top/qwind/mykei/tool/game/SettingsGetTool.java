package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class SettingsGetTool implements KeiTool {
    private final GameQueries queries;

    public SettingsGetTool(GameQueries queries) {
        this.queries = queries;
    }

    @Override
    public String name() {
        return "settings.get";
    }

    @Override
    public String description() {
        return "Read current Minecraft client options: render distance, FOV, GUI scale, graphics, volumes, language and similar settings.";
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
            return ToolResult.ok(queries.settings());
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
