package top.qwind.mykei.action;

import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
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

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        String key = ActionEventGuard.blockKey(event.getPos());
        if (event.isCanceled()) {
            ActionEventGuard.recordDenied("block.use", key);
        } else if (event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY) {
            ActionEventGuard.recordDenied("block.use.soft", key);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.isCanceled()) {
            ActionEventGuard.recordDenied("block.mine", ActionEventGuard.blockKey(event.getPos()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() && event.getTarget() != null) {
            ActionEventGuard.recordDenied("entity.interact", ActionEventGuard.entityKey(event.getTarget().getId()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.isCanceled() && event.getTarget() != null) {
            ActionEventGuard.recordDenied("entity.interact", ActionEventGuard.entityKey(event.getTarget().getId()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onAttackEntity(AttackEntityEvent event) {
        if (event.isCanceled() && event.getTarget() != null) {
            ActionEventGuard.recordDenied("entity.attack", ActionEventGuard.entityKey(event.getTarget().getId()));
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ServerActionScheduler.INSTANCE.cancelAll("Integrated server stopped");
        IntegratedServerBridge.cancelPending("Integrated server stopped");
    }
}
