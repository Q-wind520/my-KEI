package top.qwind.mykei.action;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ServerActionSupport {
    public record Context(MinecraftServer server, ServerPlayer player, ServerLevel level) {
    }

    private ServerActionSupport() {
    }

    public static Context requireContext(MinecraftServer server) {
        ServerPlayer player = IntegratedServerBridge.requireLocalPlayer(server);
        if (player.isRemoved() || player.isDeadOrDying() || player.isSpectator() || player.connection == null) {
            throw new IllegalStateException("Player is not able to interact (dead, disconnected or spectator)");
        }
        return new Context(server, player, player.serverLevel());
    }

    public static Vec3 eye(Context ctx) {
        return ctx.player().getEyePosition();
    }

    public static void requireBlockReach(Context ctx, BlockPos pos, Vec3 hitPoint) {
        Vec3 eye = eye(ctx);
        double reach = ctx.player().getBlockReach();
        if (!ReachCheck.withinDistance(eye.x, eye.y, eye.z, hitPoint.x, hitPoint.y, hitPoint.z, reach)) {
            throw new IllegalArgumentException("Target block is out of reach");
        }
    }

    public static void requireBlockLineOfSight(Context ctx, BlockPos target, Vec3 hitPoint) {
        Vec3 eye = eye(ctx);
        HitResult hit = ctx.level().clip(new ClipContext(eye, hitPoint, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, ctx.player()));
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            if (!blockHit.getBlockPos().equals(target)) {
                throw new IllegalArgumentException("Target block is not visible");
            }
        } else if (hit.getType() != HitResult.Type.MISS) {
            throw new IllegalArgumentException("Target block is not visible");
        }
    }

    public static void requireEntityReachAndSight(Context ctx, Entity target) {
        if (target == null) {
            throw new IllegalArgumentException("Entity not found");
        }
        Vec3 eye = eye(ctx);
        Vec3 center = target.position().add(0.0, target.getBbHeight() / 2.0, 0.0);
        double reach = ctx.player().getEntityReach();
        if (!ReachCheck.withinDistance(eye.x, eye.y, eye.z, center.x, center.y, center.z, reach)) {
            throw new IllegalArgumentException("Target entity is out of reach");
        }
        HitResult hit = ctx.level().clip(new ClipContext(eye, center, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, ctx.player()));
        if (hit.getType() == HitResult.Type.BLOCK) {
            throw new IllegalArgumentException("Target entity is not visible");
        }
    }

    public static BlockHitResult resolveHit(Context ctx, BlockPos pos, Direction faceOrNull) {
        if (pos == null) {
            throw new IllegalArgumentException("Block position is required");
        }
        if (faceOrNull != null) {
            Vec3 center = Vec3.atCenterOf(pos);
            Vec3 hitVec = center.add(faceOrNull.getStepX() * 0.5, faceOrNull.getStepY() * 0.5,
                    faceOrNull.getStepZ() * 0.5);
            requireBlockReach(ctx, pos, hitVec);
            Vec3 eye = eye(ctx);
            Vec3 towardFace = hitVec.subtract(eye);
            if (towardFace.lengthSqr() < 1e-9) {
                throw new IllegalArgumentException("Target block is not visible");
            }
            Vec3 clippedEnd = eye.add(towardFace.scale(1.001));
            HitResult faceClip = ctx.level().clip(new ClipContext(eye, clippedEnd, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, ctx.player()));
            if (faceClip instanceof BlockHitResult bhr && faceClip.getType() == HitResult.Type.BLOCK) {
                if (!bhr.getBlockPos().equals(pos) || bhr.getDirection() != faceOrNull) {
                    throw new IllegalArgumentException("Target block is not visible");
                }
            } else if (faceClip.getType() != HitResult.Type.MISS) {
                throw new IllegalArgumentException("Target block is not visible");
            }
            return new BlockHitResult(hitVec, faceOrNull, pos, false);
        }
        Vec3 eye = eye(ctx);
        Vec3 center = Vec3.atCenterOf(pos);
        HitResult clip = ctx.level().clip(new ClipContext(eye, center, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, ctx.player()));
        if (clip instanceof BlockHitResult blockHit && clip.getType() == HitResult.Type.BLOCK
                && blockHit.getBlockPos().equals(pos)) {
            requireBlockReach(ctx, pos, blockHit.getLocation());
            return new BlockHitResult(blockHit.getLocation(), blockHit.getDirection(), pos, false);
        }
        // Fallback for thin/interactive blocks: find a visible face center closest to the eye.
        Vec3 bestPoint = null;
        Direction bestFace = null;
        double bestDistance = Double.MAX_VALUE;
        for (Direction face : Direction.values()) {
            Vec3 hitVec = center.add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
            double distance = eye.distanceToSqr(hitVec);
            if (distance >= bestDistance) {
                continue;
            }
            HitResult faceClip = ctx.level().clip(new ClipContext(eye, hitVec, ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, ctx.player()));
            boolean clear = faceClip.getType() == HitResult.Type.MISS
                    || (faceClip instanceof BlockHitResult bhr && bhr.getBlockPos().equals(pos));
            if (!clear) {
                continue;
            }
            double reach = ctx.player().getBlockReach();
            if (!ReachCheck.withinDistance(eye.x, eye.y, eye.z, hitVec.x, hitVec.y, hitVec.z, reach)) {
                continue;
            }
            bestDistance = distance;
            bestPoint = hitVec;
            bestFace = face;
        }
        if (bestPoint == null || bestFace == null) {
            Vec3 hitVec = center.add(0, 0.5, 0);
            boolean inReach = ReachCheck.withinDistance(eye.x, eye.y, eye.z, hitVec.x, hitVec.y, hitVec.z,
                    ctx.player().getBlockReach());
            throw new IllegalArgumentException(inReach ? "Target block is not visible" : "Target block is out of reach");
        }
        return new BlockHitResult(bestPoint, bestFace, pos, false);
    }
}
