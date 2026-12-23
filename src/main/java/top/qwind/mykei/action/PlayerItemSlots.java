package top.qwind.mykei.action;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class PlayerItemSlots {
    record LocatedItem(String location, ItemStack stack) {
    }

    private PlayerItemSlots() {
    }

    static List<LocatedItem> all(ServerPlayer player) {
        List<LocatedItem> result = new ArrayList<>();
        for (int slot = 0; slot <= 40; slot++) {
            ItemStack stack = PlayerInventoryAccess.get(player.getInventory(), slot);
            if (stack != null && !stack.isEmpty()) {
                result.add(new LocatedItem("inventory:" + slot, stack));
            }
        }
        result.addAll(CuriosStorageProvider.equippedItems(player));
        return result;
    }
}
