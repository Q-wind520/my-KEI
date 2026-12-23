package top.qwind.mykei.action;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

public final class StorageContainerHandle {
    private final String id;
    private final String provider;
    private final String name;
    private final String location;
    private final ItemStack representedItem;
    private final IItemHandler handler;
    private final int slotLimitCap;
    private final Runnable changeCallback;

    public StorageContainerHandle(String id, String provider, String name, String location,
                                  ItemStack representedItem, IItemHandler handler,
                                  int slotLimitCap, Runnable changeCallback) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Storage id must not be blank");
        }
        if (handler == null) {
            throw new IllegalArgumentException("Storage handler must not be null");
        }
        this.id = id;
        this.provider = provider == null ? "" : provider;
        this.name = name == null || name.isBlank() ? id : name;
        this.location = location == null ? "" : location;
        this.representedItem = representedItem == null ? ItemStack.EMPTY : representedItem.copy();
        this.handler = handler;
        this.slotLimitCap = Math.max(0, slotLimitCap);
        this.changeCallback = changeCallback == null ? () -> { } : changeCallback;
    }

    public String id() {
        return id;
    }

    public String provider() {
        return provider;
    }

    public String name() {
        return name;
    }

    public String location() {
        return location;
    }

    public ItemStack representedItem() {
        return representedItem;
    }

    public int slots() {
        return handler.getSlots();
    }

    public int slotLimit(int slot) {
        int limit = handler.getSlotLimit(slot);
        if (slotLimitCap > 0) {
            limit = Math.min(limit, slotLimitCap);
        }
        return Math.max(1, limit);
    }

    public ItemStack stack(int slot) {
        if (slot < 0 || slot >= slots()) {
            throw new IllegalArgumentException("Invalid storage slot");
        }
        ItemStack stack = handler.getStackInSlot(slot);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    public ItemStack extract(int slot, int count, boolean simulate) {
        ItemStack result = handler.extractItem(slot, count, simulate);
        return result == null ? ItemStack.EMPTY : result;
    }

    public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
        ItemStack result = handler.insertItem(slot, stack, simulate);
        return result == null ? stack : result;
    }

    public void markChanged() {
        changeCallback.run();
    }
}
