package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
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
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            return useInternal(ctx, pos, faceOrNull, hand);
        }, 30);
    }

    @Override
    public JsonObject useMany(java.util.List<BlockUseTarget> targets, BooleanSupplier cancelled) throws Exception {
        if (targets == null || targets.isEmpty()) {
            throw new IllegalArgumentException("At least one target is required");
        }
        return IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            com.google.gson.JsonArray results = new com.google.gson.JsonArray();
            int succeeded = 0;
            int failed = 0;
            boolean stopped = false;
            for (BlockUseTarget target : targets) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    stopped = true;
                    break;
                }
                try {
                    JsonObject item = useInternal(ctx, target.pos(), target.face(), target.hand());
                    item.addProperty("ok", true);
                    results.add(item);
                    succeeded++;
                } catch (Exception e) {
                    JsonObject error = new JsonObject();
                    error.add("pos", posJson(target.pos()));
                    error.addProperty("ok", false);
                    error.addProperty("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                    results.add(error);
                    failed++;
                }
            }
            JsonObject out = new JsonObject();
            out.addProperty("attempted", results.size());
            out.addProperty("succeeded", succeeded);
            out.addProperty("failed", failed);
            out.addProperty("stopped", stopped);
            out.add("results", results);
            return out;
        }, 60);
    }

    private static JsonObject useInternal(ServerActionSupport.Context ctx, BlockPos pos, Direction faceOrNull,
                                          InteractionHand hand) throws Exception {
        InteractionHand effectiveHand = hand == null ? InteractionHand.MAIN_HAND : hand;
        BlockHitResult hit = ServerActionSupport.resolveHit(ctx, pos, faceOrNull);
        if (ctx.player().level() != ctx.level()) {
            throw new IllegalStateException("Player is not in the expected level");
        }
        ItemStack stack = ctx.player().getItemInHand(effectiveHand);
        String eventKey = ActionEventGuard.blockKey(pos);
        ActionEventGuard.clear("block.use", eventKey);
        ActionEventGuard.clear("block.use.soft", eventKey);
        InteractionResult result = ctx.player().gameMode.useItemOn(ctx.player(), ctx.level(), stack,
                effectiveHand, hit);
        boolean hardDenied = ActionEventGuard.consumeDenied("block.use", eventKey);
        boolean softDenied = ActionEventGuard.consumeDenied("block.use.soft", eventKey);
        if (hardDenied || (softDenied && (result == null || !result.consumesAction()))) {
            throw new IllegalStateException("Block interaction was blocked");
        }
        String blockId = BuiltInRegistries.BLOCK.getKey(ctx.level().getBlockState(pos).getBlock()).toString();
        JsonObject out = new JsonObject();
        out.add("pos", posJson(pos));
        out.addProperty("block", blockId);
        out.addProperty("face", hit.getDirection().getName());
        out.addProperty("hand", effectiveHand == InteractionHand.OFF_HAND ? "offhand" : "main");
        out.addProperty("result", result == null ? "PASS" : result.name());
        out.addProperty("consumed", result != null && result.consumesAction());
        return out;
    }

    @Override
    public JsonObject mine(BlockPos pos, BooleanSupplier cancelled) throws Exception {
        BooleanSupplier cancel = cancelled == null ? () -> false : cancelled;
        StartMine start = IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            if (ctx.level().getBlockState(pos).isAir()) {
                throw new IllegalArgumentException("Block is already air");
            }
            BlockHitResult hit = ServerActionSupport.resolveHit(ctx, pos, null);
            String blockId = BuiltInRegistries.BLOCK.getKey(ctx.level().getBlockState(pos).getBlock()).toString();
            float progress = ctx.level().getBlockState(pos).getDestroyProgress(ctx.player(), ctx.level(), pos);
            if (!(progress > 0.0f)) {
                throw new IllegalStateException("Block cannot be broken");
            }
            String eventKey = ActionEventGuard.blockKey(pos);
            ActionEventGuard.clear("block.mine", eventKey);
            BlockBreakGuard.clear(pos);
            ctx.player().gameMode.handleBlockBreakAction(pos,
                    ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    hit.getDirection(), ctx.level().getMaxBuildHeight(), 0);
            boolean deniedEvent = ActionEventGuard.consumeDenied("block.mine", eventKey);
            if (ctx.level().getBlockState(pos).isAir()) {
                BlockBreakGuard.clear(pos);
                return new StartMine(ctx, blockId, hit.getDirection(), true, null);
            }
            if (deniedEvent || BlockBreakGuard.consumeDenied(pos) || !isDestroying(ctx.player().gameMode)) {
                return new StartMine(ctx, blockId, hit.getDirection(), false, "Block breaking was blocked");
            }
            return new StartMine(ctx, blockId, hit.getDirection(), false, null);
        }, 30);
        if (start.blockedReason() != null) {
            abortMining(start.context(), pos, start.face());
            throw new IllegalStateException(start.blockedReason());
        }
        if (start.brokenAlready()) {
            return mineResult(pos, start.blockId(), start.face(), true, false, false);
        }
        AtomicReference<String> blockReason = new AtomicReference<>();
        int[] ticks = {0};
        CompletableFuture<Boolean> waitFuture = ServerActionScheduler.INSTANCE.await(() -> {
            if (start.context().level().getBlockState(pos).isAir()) {
                return true;
            }
            ticks[0]++;
            if (BlockBreakGuard.consumeDenied(pos)) {
                blockReason.set("Block breaking was blocked");
                return true;
            }
            if (!isValidContext(start.context())) {
                blockReason.set("Player is no longer able to continue mining");
                return true;
            }
            if (ticks[0] > 1 && !isDestroying(start.context().player().gameMode)) {
                blockReason.set("Block breaking was blocked");
                return true;
            }
            return false;
        }, MINE_TIMEOUT_MS, cancel);
        boolean finished = false;
        boolean interrupted = false;
        try {
            finished = waitFuture.get();
        } catch (InterruptedException e) {
            interrupted = true;
            waitFuture.cancel(true);
        } catch (ExecutionException e) {
            waitFuture.cancel(true);
        }
        boolean[] state = new boolean[2];
        runOnServer(start.context().server(), () -> {
            state[0] = start.context().level().getBlockState(pos).isAir();
            if (!state[0]) {
                try {
                    start.context().player().gameMode.handleBlockBreakAction(pos,
                            ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK, start.face(),
                            start.context().level().getMaxBuildHeight(), 0);
                } catch (RuntimeException ignored) {
                }
            }
        });
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        BlockBreakGuard.clear(pos);
        ActionEventGuard.clear("block.mine", ActionEventGuard.blockKey(pos));
        boolean broken = state[0];
        boolean wasCancelled = !broken && cancel.getAsBoolean();
        if (!broken && blockReason.get() != null) {
            throw new IllegalStateException(blockReason.get());
        }
        boolean timedOut = !broken && !wasCancelled && !finished && !interrupted;
        return mineResult(pos, start.blockId(), start.face(), broken, wasCancelled, timedOut);
    }

    @Override
    public JsonObject useItem(InteractionHand hand, int holdTicks, BooleanSupplier cancelled) throws Exception {
        InteractionHand effectiveHand = hand == null ? InteractionHand.MAIN_HAND : hand;
        BooleanSupplier cancel = cancelled == null ? () -> false : cancelled;
        UseItemStart start = IntegratedServerBridge.callServer(server -> {
            ServerActionSupport.Context ctx = ServerActionSupport.requireContext(server);
            ItemStack stack = ctx.player().getItemInHand(effectiveHand);
            if (stack.isEmpty()) {
                throw new IllegalStateException("Nothing in hand");
            }
            InteractionResult result = ctx.player().gameMode.useItem(ctx.player(), ctx.level(), stack, effectiveHand);
            boolean using = false;
            if (holdTicks > 0 && !ctx.player().isUsingItem()) {
                ctx.player().startUsingItem(effectiveHand);
            }
            if (holdTicks > 0) {
                using = ctx.player().isUsingItem() || (result != null && result.consumesAction());
            }
            return new UseItemStart(ctx, result == null ? "PASS" : result.name(), using);
        }, 30);
        int heldTicks = 0;
        boolean wasCancelled = false;
        boolean aborted = false;
        boolean timedOut = false;
        String abortReason = null;
        if (holdTicks > 0 && start.started()) {
            ServerActionSupport.Context ctx = start.context();
            int[] ticks = {0};
            AtomicReference<String> invalidReason = new AtomicReference<>();
            CompletableFuture<Boolean> waitFuture = ServerActionScheduler.INSTANCE.await(() -> {
                if (!isValidContext(ctx)) {
                    invalidReason.set("Player is no longer able to continue using item");
                    return true;
                }
                ticks[0]++;
                return !ctx.player().isUsingItem() || ticks[0] >= holdTicks;
            }, holdTicks * 50L + 1000L, cancel);
            boolean completed = false;
            boolean interrupted = false;
            try {
                completed = waitFuture.get();
            } catch (InterruptedException e) {
                interrupted = true;
                waitFuture.cancel(true);
            } catch (ExecutionException e) {
                waitFuture.cancel(true);
            }
            boolean cancelRequested = cancel.getAsBoolean();
            boolean invalidated = invalidReason.get() != null;
            wasCancelled = cancelRequested || interrupted;
            aborted = wasCancelled || !completed || invalidated;
            boolean stopNow = aborted;
            runOnServer(ctx.server(), () -> {
                try {
                    if (ctx.player() != null && ctx.player().isUsingItem()) {
                        if (stopNow) {
                            ctx.player().stopUsingItem();
                        } else {
                            ctx.player().releaseUsingItem();
                        }
                    }
                } catch (RuntimeException ignored) {
                }
            });
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            if (invalidated) {
                abortReason = invalidReason.get();
            } else if (!completed && !cancelRequested && !interrupted) {
                timedOut = true;
                abortReason = "Item use timed out or was aborted";
            } else if (wasCancelled) {
                abortReason = "Cancelled";
            }
            heldTicks = aborted ? 0 : ticks[0];
        }
        JsonObject out = new JsonObject();
        out.addProperty("hand", effectiveHand == InteractionHand.OFF_HAND ? "offhand" : "main");
        out.addProperty("result", start.result());
        out.addProperty("holdTicks", holdTicks);
        out.addProperty("heldTicks", heldTicks);
        out.addProperty("cancelled", wasCancelled);
        out.addProperty("aborted", aborted);
        out.addProperty("timedOut", timedOut);
        if (abortReason != null) {
            out.addProperty("reason", abortReason);
        }
        return out;
    }

    private static boolean isValidContext(ServerActionSupport.Context ctx) {
        if (ctx == null || ctx.server() == null || !ctx.server().isRunning()) {
            return false;
        }
        ServerPlayer player = ctx.player();
        if (player == null || player.isRemoved() || player.isDeadOrDying() || player.isSpectator()
                || player.connection == null) {
            return false;
        }
        return player.serverLevel() == ctx.level();
    }

    private static void abortMining(ServerActionSupport.Context ctx, BlockPos pos, Direction face) {
        runOnServer(ctx.server(), () -> ctx.player().gameMode.handleBlockBreakAction(pos,
                ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK, face,
                ctx.level().getMaxBuildHeight(), 0));
    }

    private static void runOnServer(MinecraftServer server, Runnable task) {
        if (server == null || !server.isRunning()) {
            return;
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        server.execute(() -> {
            try {
                task.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        boolean interrupted = Thread.interrupted();
        try {
            done.get(5, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private record StartMine(ServerActionSupport.Context context, String blockId, Direction face,
                             boolean brokenAlready, String blockedReason) {
    }

    private record UseItemStart(ServerActionSupport.Context context, String result, boolean started) {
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

    private static boolean isDestroying(ServerPlayerGameMode gameMode) {
        try {
            Field field = ObfuscationReflectionHelper.findField(ServerPlayerGameMode.class, "f_9249_");
            return field.getBoolean(gameMode);
        } catch (Throwable t) {
            try {
                Field field = ServerPlayerGameMode.class.getDeclaredField("isDestroyingBlock");
                field.setAccessible(true);
                return field.getBoolean(gameMode);
            } catch (Throwable ignored) {
                return true;
            }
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
