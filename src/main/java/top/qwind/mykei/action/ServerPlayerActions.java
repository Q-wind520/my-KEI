package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class ServerPlayerActions implements PlayerActions {
    private static final int DEFAULT_MAX_DISTANCE = 32;

    @Override
    public JsonObject moveTo(BlockPos feetPos, int maxDistance, BooleanSupplier cancelled) throws Exception {
        if (feetPos == null) {
            throw new IllegalArgumentException("Target position is required");
        }
        int limit = Math.max(1, Math.min(64, maxDistance <= 0 ? DEFAULT_MAX_DISTANCE : maxDistance));
        BooleanSupplier cancel = cancelled == null ? () -> false : cancelled;
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            if (!isValidContext(ctx)) {
                throw new IllegalStateException("Player is not able to move");
            }
            ServerPlayer player = ctx.player();
            BlockPos start = player.blockPosition();
            int dx = Math.abs(feetPos.getX() - start.getX());
            int dz = Math.abs(feetPos.getZ() - start.getZ());
            if (dx + dz > limit) {
                throw new IllegalArgumentException("Target is farther than maxDistance " + limit + " blocks");
            }
            if (!isStandable(ctx.level(), feetPos)) {
                throw new IllegalStateException(
                        "Target is not a safe standing position: need solid ground below and 2 blocks of clearance");
            }
            ServerWorld walkWorld = new ServerWorld(ctx.level());
            boolean[] cancelFlag = {false};
            List<BlockPos> path = awaitPath(walkWorld, start, feetPos, limit, cancel, cancelFlag);
            if (path == null) {
                throw new IllegalStateException("No walkable path to target within " + limit + " blocks");
            }
            if (cancel.getAsBoolean() || cancelFlag[0]) {
                throw new IllegalStateException("Cancelled");
            }
            double targetX = feetPos.getX() + 0.5;
            double targetY = feetPos.getY();
            double targetZ = feetPos.getZ() + 0.5;
            player.connection.teleport(targetX, targetY, targetZ, player.getYRot(), player.getXRot());
            JsonObject out = new JsonObject();
            out.add("pos", posJson(feetPos));
            out.addProperty("x", targetX);
            out.addProperty("y", targetY);
            out.addProperty("z", targetZ);
            out.addProperty("distanceBlocks", Math.max(0, path.size() - 1));
            out.addProperty("yaw", player.getYRot());
            out.addProperty("pitch", player.getXRot());
            return out;
        }, 30);
    }

    private static List<BlockPos> awaitPath(ServerWorld world, BlockPos start, BlockPos goal,
                                            int maxDistance, BooleanSupplier cancelled, boolean[] cancelFlag) {
        // Pathfinding is bounded (max 8192 nodes) and runs on the worker thread while reading
        // immutable chunk block states; skip if cancelled.
        if (cancelled.getAsBoolean()) {
            cancelFlag[0] = true;
            return null;
        }
        WalkPathfinder.Result result = WalkPathfinder.find(world, start, goal, 8192, maxDistance + 16);
        return result.found() ? result.path() : null;
    }

    @Override
    public JsonObject lookAt(Double x, Double y, Double z, BlockPos blockPos, Integer entityId) throws Exception {
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            Vec3 target;
            if (entityId != null) {
                Entity entity = ctx.level().getEntity(entityId);
                if (entity == null) {
                    throw new IllegalArgumentException("Entity not found");
                }
                if (entity == player) {
                    throw new IllegalArgumentException("Cannot look at self");
                }
                target = entity.getBoundingBox().getCenter();
            } else if (blockPos != null) {
                target = Vec3.atCenterOf(blockPos);
            } else if (x != null && y != null && z != null) {
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                    throw new IllegalArgumentException("Look target coordinates must be finite");
                }
                target = new Vec3(x, y, z);
            } else {
                throw new IllegalArgumentException("Look target requires pos, x/y/z or entityId");
            }
            Vec3 eye = player.getEyePosition();
            double dx = target.x - eye.x;
            double dy = target.y - eye.y;
            double dz = target.z - eye.z;
            if (dx * dx + dy * dy + dz * dz < 1e-8) {
                throw new IllegalArgumentException("Target is at the player's eye position");
            }
            float yaw = wrapYaw((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
            float pitch = (float) Math.max(-90.0, Math.min(90.0,
                    -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)))));
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, pitch);
            JsonObject out = new JsonObject();
            out.addProperty("yaw", yaw);
            out.addProperty("pitch", pitch);
            JsonObject targetJson = new JsonObject();
            targetJson.addProperty("x", round(target.x));
            targetJson.addProperty("y", round(target.y));
            targetJson.addProperty("z", round(target.z));
            out.add("target", targetJson);
            if (entityId != null) {
                out.addProperty("entityId", entityId);
            }
            return out;
        }, 30);
    }

    @Override
    public JsonObject rotate(Float yaw, Float pitch) throws Exception {
        if (yaw == null && pitch == null) {
            throw new IllegalArgumentException("Provide yaw and/or pitch");
        }
        if (yaw != null && !Float.isFinite(yaw)) {
            throw new IllegalArgumentException("yaw must be finite");
        }
        if (pitch != null && !Float.isFinite(pitch)) {
            throw new IllegalArgumentException("pitch must be finite");
        }
        if (pitch != null && (pitch < -90f || pitch > 90f)) {
            throw new IllegalArgumentException("pitch must be between -90 and 90");
        }
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ServerPlayer player = ctx.player();
            float newYaw = yaw == null ? player.getYRot() : wrapYaw(yaw);
            float newPitch = pitch == null ? player.getXRot() : pitch;
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), newYaw, newPitch);
            JsonObject out = new JsonObject();
            out.addProperty("yaw", newYaw);
            out.addProperty("pitch", newPitch);
            return out;
        }, 30);
    }

    private static boolean isValidContext(ServerActionSupport.Context ctx) {
        ServerPlayer player = ctx.player();
        return ctx.server() != null && ctx.server().isRunning() && player != null && !player.isRemoved()
                && !player.isDeadOrDying() && !player.isSpectator() && player.connection != null
                && player.serverLevel() == ctx.level();
    }

    private static boolean isStandable(ServerLevel level, BlockPos feet) {
        return isBodyClear(level, feet) && isFloor(level, feet.below());
    }

    private static boolean isBodyClear(ServerLevel level, BlockPos feet) {
        return passableState(level, feet) && passableState(level, feet.above());
    }

    private static boolean passableState(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.CACTUS)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.CAMPFIRE)
                || state.is(Blocks.SOUL_CAMPFIRE)) {
            return false;
        }
        return state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isFloor(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static final class ServerWorld implements WalkPathfinder.World {
        private final ServerLevel level;

        ServerWorld(ServerLevel level) {
            this.level = level;
        }

        @Override
        public List<BlockPos> neighbors(BlockPos feet) {
            List<BlockPos> result = new ArrayList<>(4);
            for (int[] dir : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                BlockPos side = feet.offset(dir[0], 0, dir[1]);
                if (isStandable(level, side)) {
                    result.add(side);
                    continue;
                }
                // Step up one block (the side block itself is the step).
                BlockPos up = side.above();
                if (isFloor(level, side) && isBodyClear(level, up)) {
                    result.add(up);
                    continue;
                }
                // Drop down 1-3 blocks.
                for (int drop = 1; drop <= 3; drop++) {
                    BlockPos down = side.below(drop);
                    if (drop > 1 && !isBodyClear(level, side.below(drop - 1))) {
                        break;
                    }
                    if (isBodyClear(level, down) && isFloor(level, down.below())) {
                        result.add(down);
                        break;
                    }
                }
            }
            return result;
        }
    }

    private static float wrapYaw(float yaw) {
        float value = yaw % 360.0f;
        if (value >= 180.0f) {
            value -= 360.0f;
        }
        if (value < -180.0f) {
            value += 360.0f;
        }
        return value;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static JsonObject posJson(BlockPos pos) {
        JsonObject out = new JsonObject();
        out.addProperty("x", pos.getX());
        out.addProperty("y", pos.getY());
        out.addProperty("z", pos.getZ());
        return out;
    }
}
