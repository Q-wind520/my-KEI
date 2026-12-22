package top.qwind.mykei.tool.game;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import top.qwind.mykei.action.PlayerActions;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolContext;
import top.qwind.mykei.tool.ToolResult;
import top.qwind.mykei.tool.ToolSupport;

public final class PlayerLookAtTool implements KeiTool {
    private final PlayerActions actions;

    public PlayerLookAtTool(PlayerActions actions) {
        this.actions = actions;
    }

    @Override
    public String name() {
        return "player.look_at";
    }

    @Override
    public String description() {
        return "Turn the player's view (yaw/pitch) to face a block position (pos, block center), coordinates (x,y,z), "
                + "or an entity by entityId. Does not move the player.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject schema = ToolSupport.objectSchema();
        JsonObject properties = new JsonObject();
        properties.add("pos", BlockToolSchema.posProperty());
        for (String axis : new String[]{"x", "y", "z"}) {
            JsonObject v = new JsonObject();
            v.addProperty("type", "number");
            properties.add(axis, v);
        }
        JsonObject entityId = new JsonObject();
        entityId.addProperty("type", "integer");
        entityId.addProperty("description", "Entity id from world.scan / player.state (targets entity center)");
        properties.add("entityId", entityId);
        schema.add("properties", properties);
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
            LookTarget target = parse(args);
            if (target.entityId != null) return "Look at entity " + target.entityId;
            if (target.pos != null) {
                return "Look at block (" + target.pos.getX() + "," + target.pos.getY() + "," + target.pos.getZ() + ")";
            }
            return "Look at (" + target.x + "," + target.y + "," + target.z + ")";
        } catch (RuntimeException e) {
            return "Invalid player.look_at arguments: " + e.getMessage();
        }
    }

    @Override
    public ToolResult execute(JsonObject args) {
        return execute(args, ToolContext.none());
    }

    @Override
    public ToolResult execute(JsonObject args, ToolContext ctx) {
        try {
            LookTarget target = parse(args);
            if (ctx != null && ctx.cancelled()) {
                return ToolResult.error("Cancelled");
            }
            return ToolResult.ok(actions.lookAt(target.x, target.y, target.z, target.pos, target.entityId));
        } catch (Exception e) {
            return ToolResult.error(ToolSupport.errorMessage(e));
        }
    }

    private static LookTarget parse(JsonObject args) {
        if (args == null) {
            throw new IllegalArgumentException("Missing target: pos, x/y/z or entityId");
        }
        boolean hasEntity = args.has("entityId") && !args.get("entityId").isJsonNull();
        boolean hasPos = args.has("pos") && !args.get("pos").isJsonNull();
        boolean hasAnyCoord = args.has("x") || args.has("y") || args.has("z");
        if ((hasEntity ? 1 : 0) + (hasPos ? 1 : 0) + (hasAnyCoord ? 1 : 0) != 1) {
            throw new IllegalArgumentException("Provide exactly one of entityId, pos or x/y/z");
        }
        if (hasEntity) {
            JsonElement e = args.get("entityId");
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("entityId must be an integer");
            }
            return new LookTarget(null, null, null, null, e.getAsInt());
        }
        if (hasPos) {
            BlockPos pos = top.qwind.mykei.action.ActionArgs.pos(args, "pos");
            return new LookTarget(null, null, null, pos, null);
        }
        if (!args.has("x") || !args.has("y") || !args.has("z")) {
            throw new IllegalArgumentException("x, y and z are all required for a coordinate target");
        }
        return new LookTarget(number(args, "x"), number(args, "y"), number(args, "z"), null, null);
    }

    private static double number(JsonObject args, String key) {
        JsonElement e = args.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        double v = e.getAsDouble();
        if (!Double.isFinite(v)) {
            throw new IllegalArgumentException(key + " must be finite");
        }
        return v;
    }

    private record LookTarget(Double x, Double y, Double z, BlockPos pos, Integer entityId) {
    }
}
