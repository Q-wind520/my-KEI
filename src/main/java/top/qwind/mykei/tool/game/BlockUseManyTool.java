package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import top.qwind.mykei.action.ActionArgs;
import top.qwind.mykei.action.BlockActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class BlockUseManyTool implements KeiTool {
    public static final int MAX_TARGETS = 32;
    private final BlockActions actions;

    public BlockUseManyTool(BlockActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "block.use_many";
    }

    @Override
    public String description() {
        return "Use the held item on up to 32 reachable blocks in one call (batch block placement/interaction). "
                + "Each target uses the same reach/line-of-sight rules as block.use; returns per-target results.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        JsonObject targets = new JsonObject();
        targets.addProperty("type", "array");
        targets.addProperty("description", "1-32 targets: {pos:{x,y,z}, face?:string, hand?:string}");
        JsonObject items = new JsonObject();
        items.addProperty("type", "object");
        JsonObject itemProps = new JsonObject();
        itemProps.add("pos", BlockToolSchema.posProperty());
        JsonObject face = new JsonObject();
        face.addProperty("type", "string");
        face.addProperty("description", "Optional face: up, down, north, south, east, west");
        itemProps.add("face", face);
        JsonObject hand = new JsonObject();
        hand.addProperty("type", "string");
        hand.addProperty("description", "main (default) or offhand");
        itemProps.add("hand", hand);
        items.add("properties", itemProps);
        JsonArray itemRequired = new JsonArray();
        itemRequired.add("pos");
        items.add("required", itemRequired);
        targets.add("items", items);
        properties.add("targets", targets);
        schema.add("properties", properties);
        JsonArray required = new JsonArray();
        required.add("targets");
        schema.add("required", required);
        return schema;
    }

    @Override
    public PermissionLevel permission() {
        return PermissionLevel.PLAY;
    }

    @Override
    public boolean requiresConfirmation() {
        return true;
    }

    @Override
    public String preview(JsonObject args) {
        try {
            List<BlockActions.BlockUseTarget> targets = parse(args);
            StringBuilder text = new StringBuilder("Use ").append(targets.size()).append(" blocks:");
            int shown = 0;
            for (BlockActions.BlockUseTarget t : targets) {
                if (shown >= 6) {
                    text.append(" ...");
                    break;
                }
                text.append(" (").append(t.pos().getX()).append(",").append(t.pos().getY())
                        .append(",").append(t.pos().getZ()).append(")");
                shown++;
            }
            return text.length() > 500 ? text.substring(0, 500) : text.toString();
        } catch (RuntimeException e) {
            return "Invalid block.use_many arguments: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            List<BlockActions.BlockUseTarget> targets = parse(args);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            return ToolResult.ok(actions.useMany(targets, ctx == null ? () -> false : ctx::cancelled));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static List<BlockActions.BlockUseTarget> parse(JsonObject args) {
        if (args == null || !args.has("targets") || !args.get("targets").isJsonArray()) {
            throw new IllegalArgumentException("Argument 'targets' must be an array of targets");
        }
        JsonArray array = args.getAsJsonArray("targets");
        if (array.size() < 1 || array.size() > MAX_TARGETS) {
            throw new IllegalArgumentException("Argument 'targets' must contain 1 to " + MAX_TARGETS + " entries");
        }
        List<BlockActions.BlockUseTarget> result = new ArrayList<>();
        for (JsonElement element : array) {
            if (element == null || !element.isJsonObject()) {
                throw new IllegalArgumentException("Each target must be an object with pos");
            }
            JsonObject target = element.getAsJsonObject();
            BlockPos pos = ActionArgs.pos(target, "pos");
            Direction face = ActionArgs.direction(target, "face", null);
            InteractionHand hand = ActionArgs.hand(target);
            result.add(new BlockActions.BlockUseTarget(pos, face, hand));
        }
        return result;
    }
}
