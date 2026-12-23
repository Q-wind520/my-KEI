package top.qwind.mykei.action;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

public final class CuriosStorageProvider implements PlayerStorageProvider {
    private static final String CURIOS_API = "top.theillusivec4.curios.api.CuriosApi";
    private static final String CURIOS_HANDLER = "top.theillusivec4.curios.api.type.capability.ICuriosItemHandler";
    private static final String STACKS_HANDLER = "top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler";

    @Override
    public String id() {
        return "curios";
    }

    @Override
    public boolean available() {
        return isAvailable();
    }

    private static boolean isAvailable() {
        try {
            Class.forName(CURIOS_API);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public void collect(ServerPlayer player, List<StorageContainerHandle> out) {
        for (Map.Entry<String, IItemHandler> entry : curioHandlers(player).entrySet()) {
            String slotId = entry.getKey();
            IItemHandler handler = entry.getValue();
            if (handler.getSlots() <= 0) {
                continue;
            }
            String containerId = "curios:" + slotId;
            Runnable changed = () -> {
                try {
                    player.inventoryMenu.broadcastChanges();
                } catch (RuntimeException ignored) {
                }
            };
            out.add(new StorageContainerHandle(containerId, id(),
                    slotId, "curios", ItemStack.EMPTY, handler, 1, changed));
        }
    }

    static List<PlayerItemSlots.LocatedItem> equippedItems(ServerPlayer player) {
        List<PlayerItemSlots.LocatedItem> result = new ArrayList<>();
        for (Map.Entry<String, IItemHandler> entry : curioHandlers(player).entrySet()) {
            IItemHandler handler = entry.getValue();
            for (int index = 0; index < handler.getSlots(); index++) {
                ItemStack stack;
                try {
                    stack = handler.getStackInSlot(index);
                } catch (RuntimeException e) {
                    continue;
                }
                if (stack != null && !stack.isEmpty()) {
                    result.add(new PlayerItemSlots.LocatedItem(
                            "curios:" + entry.getKey() + ":" + index, stack));
                }
            }
        }
        return result;
    }

    static Map<String, IItemHandler> curioHandlers(ServerPlayer player) {
        Map<String, IItemHandler> result = new LinkedHashMap<>();
        if (player == null || !isAvailable()) {
            return result;
        }
        try {
            Class<?> api = Class.forName(CURIOS_API);
            Method getInventory = api.getMethod("getCuriosInventory", LivingEntity.class);
            Object rawOptional = getInventory.invoke(null, player);
            if (!(rawOptional instanceof LazyOptional<?> lazy)) {
                return result;
            }
            Object rawInventory = lazy.resolve().orElse(null);
            if (rawInventory == null) {
                return result;
            }
            Class<?> handlerInterface = Class.forName(CURIOS_HANDLER);
            Object rawMap = handlerInterface.getMethod("getCurios").invoke(rawInventory);
            if (!(rawMap instanceof Map<?, ?> map)) {
                return result;
            }
            Class<?> stacksInterface = Class.forName(STACKS_HANDLER);
            Map<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() instanceof String key && entry.getValue() != null) {
                    sorted.put(key, entry.getValue());
                }
            }
            for (Map.Entry<String, Object> entry : sorted.entrySet()) {
                try {
                    Object rawStacks = stacksInterface.getMethod("getStacks").invoke(entry.getValue());
                    if (rawStacks instanceof IItemHandler itemHandler) {
                        result.put(entry.getKey(), itemHandler);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }
}
