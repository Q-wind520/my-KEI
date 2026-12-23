package top.qwind.mykei.action;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

public final class SophisticatedBackpacksStorageProvider implements PlayerStorageProvider {
    private static final String CAPABILITY = "net.p3pp3rf1y.sophisticatedbackpacks.api.CapabilityBackpackWrapper";
    private static final String STORAGE_WRAPPER = "net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper";

    @Override
    public String id() {
        return "sophisticatedbackpacks";
    }

    @Override
    public boolean available() {
        try {
            Class.forName(CAPABILITY);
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
        Capability<Object> capability;
        try {
            Class<?> capClass = Class.forName(CAPABILITY);
            Object rawCapability = capClass.getMethod("getCapabilityInstance").invoke(null);
            if (!(rawCapability instanceof Capability<?> raw)) {
                return;
            }
            @SuppressWarnings("unchecked")
            Capability<Object> cast = (Capability<Object>) raw;
            capability = cast;
        } catch (Throwable ignored) {
            return;
        }
        for (PlayerItemSlots.LocatedItem located : PlayerItemSlots.all(player)) {
            ItemStack stack = located.stack();
            if (!isBackpack(stack)) {
                continue;
            }
            try {
                LazyOptional<Object> lazy = stack.getCapability(capability);
                Object wrapper = lazy.resolve().orElse(null);
                if (wrapper == null) {
                    continue;
                }
                Class<?> wrapperInterface = Class.forName(STORAGE_WRAPPER);
                Object rawHandler = wrapperInterface.getMethod("getInventoryHandler").invoke(wrapper);
                if (!(rawHandler instanceof IItemHandler handler) || handler.getSlots() <= 0) {
                    continue;
                }
                Runnable changed = () -> {
                    try {
                        player.inventoryMenu.broadcastChanges();
                    } catch (RuntimeException ignored) {
                    }
                };
                out.add(new StorageContainerHandle("backpack:" + located.location(), id(),
                        stack.getHoverName().getString(), located.location(), stack.copy(),
                        handler, 0, changed));
            } catch (Throwable ignored) {
            }
        }
    }

    static boolean isBackpack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && "sophisticatedbackpacks".equals(id.getNamespace())
                && id.getPath().endsWith("backpack");
    }
}
