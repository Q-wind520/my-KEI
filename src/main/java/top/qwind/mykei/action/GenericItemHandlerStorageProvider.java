package top.qwind.mykei.action;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

public final class GenericItemHandlerStorageProvider implements PlayerStorageProvider {
    @Override
    public String id() {
        return "item_handler";
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public void collect(ServerPlayer player, List<StorageContainerHandle> out) {
        if (player == null) {
            return;
        }
        for (PlayerItemSlots.LocatedItem located : PlayerItemSlots.all(player)) {
            ItemStack stack = located.stack();
            if (isSpecialized(stack)) {
                continue;
            }
            try {
                LazyOptional<IItemHandler> lazy = stack.getCapability(ForgeCapabilities.ITEM_HANDLER);
                IItemHandler handler = lazy.resolve().orElse(null);
                if (handler == null || handler.getSlots() <= 0) {
                    continue;
                }
                Runnable changed = () -> {
                    try {
                        player.inventoryMenu.broadcastChanges();
                    } catch (RuntimeException ignored) {
                    }
                };
                out.add(new StorageContainerHandle("item_handler:" + located.location(), id(),
                        stack.getHoverName().getString(), located.location(), stack.copy(),
                        handler, 0, changed));
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean isSpecialized(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            return false;
        }
        if ("sophisticatedbackpacks".equals(id.getNamespace()) && id.getPath().endsWith("backpack")) {
            return true;
        }
        return "toolbelt".equals(id.getNamespace()) && "belt".equals(id.getPath());
    }
}
