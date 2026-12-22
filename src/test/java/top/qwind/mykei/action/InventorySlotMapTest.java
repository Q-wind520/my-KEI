package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class InventorySlotMapTest {
    @Test
    void mapsAllSlotsToRegionsAndIndices() {
        assertEquals(new InventorySlotMap.SlotRef(0, "hotbar"), InventorySlotMap.resolve(0, 41));
        assertEquals(new InventorySlotMap.SlotRef(8, "hotbar"), InventorySlotMap.resolve(8, 41));
        assertEquals(new InventorySlotMap.SlotRef(9, "main"), InventorySlotMap.resolve(9, 41));
        assertEquals(new InventorySlotMap.SlotRef(35, "main"), InventorySlotMap.resolve(35, 41));
        assertEquals(new InventorySlotMap.SlotRef(3, "armor"), InventorySlotMap.resolve(36, 41));
        assertEquals(new InventorySlotMap.SlotRef(2, "armor"), InventorySlotMap.resolve(37, 41));
        assertEquals(new InventorySlotMap.SlotRef(1, "armor"), InventorySlotMap.resolve(38, 41));
        assertEquals(new InventorySlotMap.SlotRef(0, "armor"), InventorySlotMap.resolve(39, 41));
        assertEquals(new InventorySlotMap.SlotRef(40, "offhand"), InventorySlotMap.resolve(40, 41));
    }

    @Test
    void rejectsInvalidSlotsAndSize() {
        assertThrows(IllegalArgumentException.class, () -> InventorySlotMap.resolve(-1, 41));
        assertThrows(IllegalArgumentException.class, () -> InventorySlotMap.resolve(41, 41));
        assertThrows(IllegalArgumentException.class, () -> InventorySlotMap.resolve(40, 40));
        assertThrows(IllegalArgumentException.class, () -> InventorySlotMap.resolve(0, 0));
        assertTrue(InventorySlotMap.isArmorSlot(36));
        assertTrue(InventorySlotMap.isArmorSlot(39));
        assertFalse(InventorySlotMap.isArmorSlot(35));
        assertFalse(InventorySlotMap.isArmorSlot(40));
        assertTrue(InventorySlotMap.isOffhandSlot(40));
        assertFalse(InventorySlotMap.isOffhandSlot(39));
    }
}
