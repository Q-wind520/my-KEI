package top.qwind.mykei.client;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import top.qwind.mykei.MyKeiMod;
import top.qwind.mykei.action.ActionController;

@Mod.EventBusSubscriber(modid = MyKeiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class KeiClientEvents {
    private static boolean openRequested;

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
        KeiChatController controller = KeiService.controllerIfCreated();
        if (controller != null && controller.pendingConfirmation() != null) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen == null && !minecraft.isPaused()) {
                minecraft.setScreen(new KeiScreen());
            }
        }
    }
}
