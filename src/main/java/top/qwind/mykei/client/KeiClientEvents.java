package top.qwind.mykei.client;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.qwind.mykei.MyKeiMod;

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
    }
}
