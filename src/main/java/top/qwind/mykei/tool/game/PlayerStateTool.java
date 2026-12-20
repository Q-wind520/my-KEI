package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class PlayerStateTool implements KeiTool {
    private final GameQueries queries;

    public PlayerStateTool(GameQueries queries) {
        this.queries = queries;
    }

    @Override
    public String name() {
        return "player.state";
    }

    @Override
    public String description() {
        return "Read player state: name, position, block position, health, hunger, experience, game mode, facing, held items, armor and targeted block.";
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
            return ToolResult.ok(queries.playerState());
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }
}
