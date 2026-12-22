package top.qwind.mykei.action;

import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class PlayerInventoryAccess {
    private PlayerInventoryAccess() {
    }

    static ItemStack get(Inventory inventory, int slot) {
        InventorySlotMap.SlotRef ref = InventorySlotMap.resolve(slot, 41);
        if ("armor".equals(ref.region())) {
            return inventory.getArmor(ref.index());
        }
        if ("offhand".equals(ref.region())) {
            return inventory.offhand.get(0);
        }
        return inventory.items.get(ref.index());
    }

    static void set(Inventory inventory, int slot, ItemStack stack) {
        InventorySlotMap.SlotRef ref = InventorySlotMap.resolve(slot, 41);
        ItemStack value = stack == null ? ItemStack.EMPTY : stack;
        if ("armor".equals(ref.region())) {
            inventory.armor.set(ref.index(), value);
        } else if ("offhand".equals(ref.region())) {
            inventory.offhand.set(0, value);
        } else {
            inventory.items.set(ref.index(), value);
        }
    }

    static boolean canAccept(int slot, ItemStack stack) {
        if (!InventorySlotMap.isArmorSlot(slot)) {
            return true;
        }
        EquipmentSlot expected = switch (slot) {
            case 36 -> EquipmentSlot.HEAD;
            case 37 -> EquipmentSlot.CHEST;
            case 38 -> EquipmentSlot.LEGS;
            default -> EquipmentSlot.FEET;
        };
        return LivingEntity.getEquipmentSlotForItem(stack) == expected;
    }

    static ItemStack withCount(ItemStack stack, int count) {
        if (count <= 0 || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack copy = stack.copy();
        copy.setCount(count);
        return copy;
    }

    static JsonObject summary(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        JsonObject out = new JsonObject();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        out.addProperty("id", id == null ? "unknown" : id.toString());
        out.addProperty("name", stack.getHoverName().getString());
        out.addProperty("count", stack.getCount());
        return out;
    }
}
