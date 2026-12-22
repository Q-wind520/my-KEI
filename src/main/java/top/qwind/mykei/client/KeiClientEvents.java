package top.qwind.mykei.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.Commands;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import top.qwind.mykei.MyKeiMod;
import top.qwind.mykei.action.ActionController;

@Mod.EventBusSubscriber(modid = MyKeiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class KeiClientEvents {
    private static boolean openRequested;
    private static Screen lastScreen;

    private KeiClientEvents() {
    }

    public static void requestOpen() {
        openRequested = true;
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("kei")
                .executes(ctx -> {
                    requestOpen();
                    return 1;
                })
                .then(Commands.literal("stop").executes(ctx -> {
                    KeiService.stopActive();
                    return 1;
                })));
        MyKeiMod.LOGGER.info("Registered client command /kei");
    }

    @SubscribeEvent
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        ScreenCaptureService.onRenderGuiPost(event);
        KeiActionHud.render(event.getGuiGraphics(), Minecraft.getInstance().getWindow().getGuiScaledWidth());
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        ScreenCaptureService.onScreenRenderPost(event);
        KeiConfirmationOverlay.onScreenRenderPost(event);
    }

    @SubscribeEvent
    public static void onOverlayMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (KeiConfirmationOverlay.handleMousePressed(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onOverlayMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (KeiConfirmationOverlay.isShowingOverlay()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onOverlayKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (KeiConfirmationOverlay.handleKeyPressed(event.getKeyCode())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onOverlayKeyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (KeiConfirmationOverlay.isShowingOverlay()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onOverlayCharTyped(ScreenEvent.CharacterTyped.Pre event) {
        if (KeiConfirmationOverlay.isShowingOverlay()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onOverlayMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (KeiConfirmationOverlay.isShowingOverlay()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onInputKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS) {
            cancelActionOnGameplayInput();
        }
    }

    @SubscribeEvent
    public static void onInputMouse(InputEvent.MouseButton event) {
        if (event.getAction() == GLFW.GLFW_PRESS) {
            cancelActionOnGameplayInput();
        }
    }

    private static void cancelActionOnGameplayInput() {
        ActionController actions = KeiService.actionController();
        Minecraft minecraft = Minecraft.getInstance();
        if (actions != null && actions.isActive() && minecraft.screen == null) {
            KeiService.stopActive();
            actions.cancel();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (openRequested) {
            openRequested = false;
            Minecraft.getInstance().setScreen(new KeiScreen());
        }
        while (KeiKeys.OPEN_KEI.consumeClick()) {
            Minecraft.getInstance().setScreen(new KeiScreen());
        }
        KeiService.releaseInputIfIdle();
        Minecraft minecraft = Minecraft.getInstance();
        Screen current = minecraft.screen;
        Screen previous = lastScreen;
        lastScreen = current;
        KeiChatController controller = KeiService.controllerIfCreated();
        FallbackSession fallback = KeiService.fallbackSession();
        if (fallback != null) {
            boolean previousKei = previous instanceof KeiScreen || previous instanceof KeiSettingsScreen;
            boolean currentKei = current instanceof KeiScreen || current instanceof KeiSettingsScreen;
            if (!fallback.isActive() && previousKei && current != null && !currentKei
                    && controller != null && (controller.isRunning() || controller.pendingConfirmation() != null)) {
                fallback.begin(true);
            }
            if (fallback.isActive()) {
                if (currentKei) {
                    fallback.close();
                } else if (current == null && (controller == null || !controller.isRunning())) {
                    if (fallback.canReopenKei()) {
                        minecraft.setScreen(new KeiScreen());
                        lastScreen = minecraft.screen;
                    }
                    fallback.close();
                } else if (current == null && controller != null && controller.isRunning()) {
                    fallback.requestReopen();
                }
            }
        }
        if (controller != null && controller.pendingConfirmation() != null) {
            if (minecraft.screen == null && !minecraft.isPaused()) {
                minecraft.setScreen(new KeiScreen());
                lastScreen = minecraft.screen;
            }
        }
    }
}
