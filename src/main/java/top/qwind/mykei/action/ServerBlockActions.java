package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

public final class ServerBlockActions implements BlockActions {
    private static final long MINE_TIMEOUT_MS = 60_000L;

    @Override
    public JsonObject use(BlockPos pos, Direction faceOrNull, InteractionHand hand) throws Exception {
        InteractionHand effectiveHand = hand == null ? InteractionHand.MAIN_HAND : hand;
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            BlockHitResult hit = ServerActionSupport.resolveHit(ctx, pos, faceOrNull);
            if (ctx.player().level() != ctx.level()) {
                throw new IllegalStateException("Player is not in the expected level");
            }
            ItemStack stack = ctx.player().getItemInHand(effectiveHand);
            InteractionResult result = ctx.player().gameMode.useItemOn(ctx.player(), ctx.level(), stack,
                    effectiveHand, hit);
            String blockId = BuiltInRegistries.BLOCK.getKey(ctx.level().getBlockState(pos).getBlock()).toString();
            JsonObject out = new JsonObject();
            out.add("pos", posJson(pos));
            out.addProperty("block", blockId);
            out.addProperty("face", hit.getDirection().getName());
            out.addProperty("hand", effectiveHand == InteractionHand.OFF_HAND ? "offhand" : "main");
            out.addProperty("result", result == null ? "PASS" : result.name());
            out.addProperty("consumed", result != null && result.consumesAction());
            return out;
        }, 30);
    }

    @Override
    public JsonObject mine(BlockPos pos, BooleanSupplier cancelled) throws Exception {
        BooleanSupplier cancel = cancelled == null ? () -> false : cancelled;
        AtomicReference<ServerActionSupport.Context> contextRef = new AtomicReference<>();
        AtomicReference<String> blockRef = new AtomicReference<>();
        AtomicReference<Direction> faceRef = new AtomicReference<>();
        StartResult start = IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            if (ctx.level().getBlockState(pos).isAir()) {
                throw new IllegalArgumentException("Block is already air");
            }
            BlockHitResult hit = ServerActionSupport.resolveHit(ctx, pos, null);
            String blockId = BuiltInRegistries.BLOCK.getKey(ctx.level().getBlockState(pos).getBlock()).toString();
            contextRef.set(ctx);
            blockRef.set(blockId);
            faceRef.set(hit.getDirection());
            ctx.player().gameMode.handleBlockBreakAction(pos,
                    ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    hit.getDirection(), ctx.level().getMaxBuildHeight(), 0);
            if (ctx.level().getBlockState(pos).isAir()) {
                return new StartResult(true);
            }
            if (!isDestroying(ctx.player().gameMode)) {
                throw new IllegalStateException("Block breaking was blocked");
            }
            return new StartResult(false);
        }, 30);
        if (start.broken()) {
            return mineResult(pos, blockRef.get(), faceRef.get(), true, false, false);
        }
        ServerActionSupport.Context ctx = contextRef.get();
        boolean done;
        try {
            done = ServerActionScheduler.INSTANCE.await(() -> ctx.level().getBlockState(pos).isAir(),
                    MINE_TIMEOUT_MS, cancel).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            done = false;
        }
        boolean broken = ctx.level().getBlockState(pos).isAir();
        boolean wasCancelled = !broken && cancel.getAsBoolean();
        boolean timedOut = !broken && !wasCancelled && !done;
        if (!broken) {
            try {
                IntegratedServerBridge.callServer(server -> {
                    ServerActionSupport.Context current = ServerActionSupport.requireContext(server);
                    current.player().gameMode.handleBlockBreakAction(pos,
                            ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK,
                            faceRef.get(), current.level().getMaxBuildHeight(), 0);
                    return null;
                }, 10);
            } catch (Exception ignored) {
            }
        }
        return mineResult(pos, blockRef.get(), faceRef.get(), broken, wasCancelled, timedOut);
    }

    private static JsonObject mineResult(BlockPos pos, String blockId, Direction face, boolean broken,
                                         boolean cancelled, boolean timedOut) {
        JsonObject out = new JsonObject();
        out.add("pos", posJson(pos));
        out.addProperty("block", blockId);
        if (face != null) {
            out.addProperty("face", face.getName());
        }
        out.addProperty("broken", broken);
        out.addProperty("cancelled", cancelled);
        out.addProperty("timedOut", timedOut);
        return out;
    }

    @Override
    public JsonObject useItem(InteractionHand hand, int holdTicks, BooleanSupplier cancelled) throws Exception {
        InteractionHand effectiveHand = hand == null ? InteractionHand.MAIN_HAND : hand;
        BooleanSupplier cancel = cancelled == null ? () -> false : cancelled;
        AtomicReference<ServerActionSupport.Context> contextRef = new AtomicReference<>();
        AtomicReference<String> resultRef = new AtomicReference<>("PASS");
        boolean started = IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ItemStack stack = ctx.player().getItemInHand(effectiveHand);
            if (stack.isEmpty()) {
                throw new IllegalStateException("Nothing in hand");
            }
            InteractionResult result = ctx.player().gameMode.useItem(ctx.player(), ctx.level(), stack, effectiveHand);
            resultRef.set(result == null ? "PASS" : result.name());
            contextRef.set(ctx);
            if (holdTicks > 0 && !ctx.player().isUsingItem()) {
                ctx.player().startUsingItem(effectiveHand);
            }
            return holdTicks > 0 && (ctx.player().isUsingItem() || result != null && result.consumesAction());
        }, 30);
        int heldTicks = 0;
        boolean wasCancelled = false;
        if (holdTicks > 0 && started) {
            ServerActionSupport.Context ctx = contextRef.get();
            int[] ticks = {0};
            boolean completed;
            try {
                completed = ServerActionScheduler.INSTANCE.await(() -> {
                    ticks[0]++;
                    return !ctx.player().isUsingItem() || ticks[0] >= holdTicks;
                }, holdTicks * 50L + 1000L, cancel).get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                completed = false;
            }
            heldTicks = ticks[0];
            wasCancelled = cancel.getAsBoolean();
            try {
                IntegratedServerBridge.callServer(server -> {
                    ServerActionSupport.Context current = ServerActionSupport.requireContext(server);
                    if (current.player().isUsingItem()) {
                        current.player().releaseUsingItem();
                    }
                    return null;
                }, 10);
            } catch (Exception ignored) {
            }
            if (wasCancelled) {
                heldTicks = 0;
            } else if (!completed) {
                heldTicks = 0;
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("hand", effectiveHand == InteractionHand.OFF_HAND ? "offhand" : "main");
        out.addProperty("result", resultRef.get());
        out.addProperty("holdTicks", holdTicks);
        out.addProperty("heldTicks", heldTicks);
        out.addProperty("cancelled", wasCancelled);
        return out;
    }

    private record StartResult(boolean broken) {
    }

    private static boolean isDestroying(ServerPlayerGameMode gameMode) {
        try {
            Field field = ObfuscationReflectionHelper.findField(ServerPlayerGameMode.class, "f_9249_");
            return field.getBoolean(gameMode);
        } catch (Throwable t) {
            return true;
        }
    }

    private static JsonObject posJson(BlockPos pos) {
        JsonObject out = new JsonObject();
        out.addProperty("x", pos.getX());
        out.addProperty("y", pos.getY());
        out.addProperty("z", pos.getZ());
        return out;
    }
}
