package top.qwind.mykei.action;

import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

public final class ToolBeltStorageProvider implements PlayerStorageProvider {
    private static final String TOOLBELT_ITEM = "dev.gigaherz.toolbelt.belt.ToolBeltItem";
    private static final String TOOLBELT_FINDER = "dev.gigaherz.toolbelt.BeltFinder";
    private static final String BELT_GETTER = "dev.gigaherz.toolbelt.BeltFinder$BeltGetter";
    private static final String TOOLBELT_INVENTORY = "dev.gigaherz.toolbelt.belt.ToolBeltInventory";

    @Override
    public String id() {
        return "toolbelt";
    }

    @Override
    public boolean available() {
        try {
            Class.forName(TOOLBELT_ITEM);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public void collect(ServerPlayer player, List<StorageContainerHandle> out) {
        if (player == null || !available()) {
            return;
        }
        try {
            Class<?> finder = Class.forName(TOOLBELT_FINDER);
            Object rawOptional = finder.getMethod("findBelt", LivingEntity.class).invoke(null, player);
            if (!(rawOptional instanceof Optional<?> optional) || optional.isEmpty()) {
                return;
            }
            Object getter = optional.get();
            Class<?> getterInterface = Class.forName(BELT_GETTER);
            Object rawBelt = getterInterface.getMethod("getBelt").invoke(getter);
            if (!(rawBelt instanceof ItemStack belt) || belt.isEmpty()) {
                return;
            }
            Class<?> inventoryClass = Class.forName(TOOLBELT_INVENTORY);
            Object rawInventory = inventoryClass.getConstructor(ItemStack.class).newInstance(belt);
            if (!(rawInventory instanceof IItemHandler handler) || handler.getSlots() <= 0) {
                return;
            }
            Runnable changed = () -> {
                try {
                    finder.getMethod("sendSync", Player.class).invoke(null, player);
                } catch (Throwable ignored) {
                }
                try {
                    player.inventoryMenu.broadcastChanges();
                } catch (RuntimeException ignored) {
                }
            };
            out.add(new StorageContainerHandle("toolbelt:belt", id(), belt.getHoverName().getString(),
                    "toolbelt:belt", belt.copy(), handler, 0, changed));
        } catch (Throwable ignored) {
        }
    }
}
