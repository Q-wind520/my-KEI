package top.qwind.mykei.action;

import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.qwind.mykei.MyKeiMod;

@Mod.EventBusSubscriber(modid = MyKeiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ServerTickHook {
    private ServerTickHook() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ServerActionScheduler.INSTANCE.tick();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) {
            BlockBreakGuard.recordDenied(event.getPos());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ServerActionScheduler.INSTANCE.cancelAll("Integrated server stopped");
        IntegratedServerBridge.cancelPending("Integrated server stopped");
    }
}
