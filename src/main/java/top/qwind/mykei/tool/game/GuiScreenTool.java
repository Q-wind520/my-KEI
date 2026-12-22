package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class GuiScreenTool implements KeiTool {
    private final GameQueries queries;

    public GuiScreenTool(GameQueries queries) {
        this.queries = queries;
    }

    @Override
    public String name() {
        return "gui.screen";
    }

    @Override
    public String description() {
        return "Read the currently open screen as structured slots (x/y, item, container flag) and widgets (type, bounds, label) for GUI fallback. Returns readable=false, reason=own_ui when KEI OS itself is open.";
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
            return ToolResult.ok(queries.currentScreen());
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
