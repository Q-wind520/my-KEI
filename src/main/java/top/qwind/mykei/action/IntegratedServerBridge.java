package top.qwind.mykei.action;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import top.qwind.mykei.util.KeiThreads;

public final class IntegratedServerBridge {
    @FunctionalInterface
    public interface ServerTask<T> {
        T run(MinecraftServer server) throws Exception;
    }

    private static final Set<CompletableFuture<?>> PENDING = ConcurrentHashMap.newKeySet();

    private IntegratedServerBridge() {
    }

    public static void cancelPending(String reason) {
        String message = reason == null || reason.isBlank() ? "Integrated server stopped" : reason;
        for (CompletableFuture<?> future : List.copyOf(PENDING)) {
            future.completeExceptionally(new IllegalStateException(message));
        }
        PENDING.clear();
    }

    public static MinecraftServer requirePrivateServer() throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.level == null || minecraft.player == null) {
                throw new IllegalStateException("Direct actions require a private single-player integrated server");
            }
            if (minecraft.isPaused()) {
                throw new IllegalStateException("Game is paused");
            }
            MinecraftServer server = minecraft.getSingleplayerServer();
            if (server == null) {
                throw new IllegalStateException("Direct actions require a private single-player integrated server");
            }
            if (!SingleplayerGuard.isPrivateSingleplayer(true, server.getPlayerList().getPlayerCount())) {
                throw new IllegalStateException("Direct actions require a private single-player integrated server");
            }
            return server;
        });
    }

    public static <T> T callServer(ServerTask<T> task, long timeoutSeconds) throws Exception {
        if (task == null) {
            throw new IllegalArgumentException("Server task must not be null");
        }
        MinecraftServer server = requirePrivateServer();
        if (!server.isRunning()) {
            throw new IllegalStateException("Integrated server is not running");
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        PENDING.add(future);
        server.execute(() -> {
            try {
                future.complete(task.run(server));
            } catch (Throwable t) {
                future.completeExceptionally(t);
            } finally {
                PENDING.remove(future);
            }
        });
        try {
            return future.get(Math.max(1, timeoutSeconds), TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new IllegalStateException("Server action timed out");
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Cancelled");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Error error) {
                throw error;
            }
            if (cause instanceof Exception exception) {
                throw exception;
            }
            throw new IllegalStateException(cause == null ? "Server action failed" : cause.getMessage(), cause);
        } finally {
            PENDING.remove(future);
        }
    }

    public static ServerPlayer requireLocalPlayer(MinecraftServer server) {
        if (server == null) {
            throw new IllegalStateException("Integrated server is not available");
        }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            throw new IllegalStateException("No local player is online");
        }
        return players.get(0);
    }
}
