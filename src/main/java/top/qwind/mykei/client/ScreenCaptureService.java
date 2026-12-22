package top.qwind.mykei.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import top.qwind.mykei.tool.game.GameQueries;
import top.qwind.mykei.util.KeiThreads;

/**
 * Captures the current game view on the render thread. The RenderGuiEvent.Post
 * hook runs after the world and HUD are rendered but before the open screen
 * (including KEI OS) is drawn, so the own UI is excluded without re-creating frames.
 */
public final class ScreenCaptureService {
    public static final int MAX_DIMENSION = 1280;
    private static final AtomicReference<Pending> PENDING = new AtomicReference<>();

    private record Pending(Path screenshotDir, CompletableFuture<GameQueries.ScreenshotResult> future,
                           boolean includeScreen) {
    }

    private ScreenCaptureService() {
    }

    public static void request(Path screenshotDir, CompletableFuture<GameQueries.ScreenshotResult> future) {
        request(screenshotDir, future, false);
    }

    public static void request(Path screenshotDir, CompletableFuture<GameQueries.ScreenshotResult> future,
                               boolean includeScreen) {
        if (screenshotDir == null || future == null) {
            throw new IllegalArgumentException("screenshot request is incomplete");
        }
        Pending pending = new Pending(screenshotDir, future, includeScreen);
        if (!PENDING.compareAndSet(null, pending)) {
            future.completeExceptionally(new IllegalStateException("Another screenshot is already in progress"));
        }
    }

    public static void cancel(CompletableFuture<?> future) {
        if (future == null) {
            return;
        }
        PENDING.updateAndGet(pending -> pending != null && pending.future == future ? null : pending);
    }

    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        Pending pending = PENDING.get();
        if (pending == null || pending.includeScreen() || pending.future.isDone()
                || !PENDING.compareAndSet(pending, null)) {
            return;
        }
        capture(pending, event.getGuiGraphics());
    }

    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        Pending pending = PENDING.get();
        if (pending == null || !pending.includeScreen() || pending.future.isDone()
                || !PENDING.compareAndSet(pending, null)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null || minecraft.screen instanceof KeiScreen
                || minecraft.screen instanceof KeiSettingsScreen) {
            pending.future.completeExceptionally(
                    new IllegalStateException("include_screen requires an open non-KEI screen"));
            return;
        }
        capture(pending, event.getGuiGraphics());
    }

    private static void capture(Pending pending, net.minecraft.client.gui.GuiGraphics graphics) {
        NativeImage image = null;
        try {
            graphics.flush();
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null || minecraft.player == null) {
                pending.future.completeExceptionally(new IllegalStateException("Player is not in a world"));
                return;
            }
            image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget());
            int originalWidth = image.getWidth();
            int originalHeight = image.getHeight();
            if (originalWidth <= 0 || originalHeight <= 0) {
                throw new IllegalStateException("Captured screenshot is empty");
            }
            NativeImage output = image;
            int width = originalWidth;
            int height = originalHeight;
            if (Math.max(originalWidth, originalHeight) > MAX_DIMENSION
                    && image.format() == NativeImage.Format.RGBA) {
                double scale = MAX_DIMENSION / (double) Math.max(originalWidth, originalHeight);
                width = Math.max(1, (int) Math.round(originalWidth * scale));
                height = Math.max(1, (int) Math.round(originalHeight * scale));
                NativeImage scaled = new NativeImage(NativeImage.Format.RGBA, width, height, false);
                image.resizeSubRectTo(0, 0, originalWidth, originalHeight, scaled);
                image.close();
                image = scaled;
                output = scaled;
            }
            String name = "screen-" + System.currentTimeMillis() + ".png";
            Path target = pending.screenshotDir.resolve(name);
            NativeImage finalImage = output;
            int finalWidth = width;
            int finalHeight = height;
            CompletableFuture.runAsync(() -> {
                try {
                    Files.createDirectories(pending.screenshotDir);
                    finalImage.writeToFile(target);
                    finalImage.close();
                    JsonObject data = new JsonObject();
                    data.addProperty("width", finalWidth);
                    data.addProperty("height", finalHeight);
                    data.addProperty("originalWidth", originalWidth);
                    data.addProperty("originalHeight", originalHeight);
                    data.addProperty("path", "mykei/screenshots/" + name);
                    data.addProperty("excludedOwnUi", true);
                    data.addProperty("includeScreen", pending.includeScreen());
                    data.addProperty("imageAttached", true);
                    data.addProperty("note", pending.includeScreen()
                            ? "Captured the currently open non-KEI screen for GUI fallback; KEI OS overlay is excluded. The image is attached to the model context."
                            : "Captured game view (world + HUD); all screens including KEI OS are excluded. The image is attached to the model context.");
                    pending.future.complete(new GameQueries.ScreenshotResult(data, target));
                } catch (Throwable t) {
                    try {
                        finalImage.close();
                    } catch (RuntimeException ignored) {
                    }
                    pending.future.completeExceptionally(t);
                }
            });
        } catch (Throwable t) {
            if (image != null) {
                try {
                    image.close();
                } catch (RuntimeException ignored) {
                }
            }
            pending.future.completeExceptionally(t);
        }
    }
}
