package top.qwind.mykei.action;

public final class InventorySlotMap {
    public record SlotRef(int index, String region) {
    }

    private InventorySlotMap() {
    }

    public static SlotRef resolve(int slot, int size) {
        if (slot < 0 || slot > 40 || slot >= size) {
            throw new IllegalArgumentException("Invalid inventory slot");
        }
        if (slot <= 8) {
            return new SlotRef(slot, "hotbar");
        }
        if (slot <= 35) {
            return new SlotRef(slot, "main");
        }
        return switch (slot) {
            case 36 -> new SlotRef(3, "armor");
            case 37 -> new SlotRef(2, "armor");
            case 38 -> new SlotRef(1, "armor");
            case 39 -> new SlotRef(0, "armor");
            default -> new SlotRef(40, "offhand");
        };
    }

    public static boolean isArmorSlot(int slot) {
        return slot >= 36 && slot <= 39;
    }

    public static boolean isOffhandSlot(int slot) {
        return slot == 40;
    }
}
