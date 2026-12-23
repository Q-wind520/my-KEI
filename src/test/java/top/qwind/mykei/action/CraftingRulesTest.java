package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class CraftingRulesTest {
    @Test
    void computesRequiredCraftsRoundedUp() {
        assertEquals(1, CraftingRules.requiredCrafts(1, 1));
        assertEquals(3, CraftingRules.requiredCrafts(3, 1));
        assertEquals(1, CraftingRules.requiredCrafts(1, 4));
        assertEquals(1, CraftingRules.requiredCrafts(4, 4));
        assertEquals(2, CraftingRules.requiredCrafts(5, 4));
        assertEquals(16, CraftingRules.requiredCrafts(64, 4));
        assertThrows(IllegalArgumentException.class, () -> CraftingRules.requiredCrafts(1, 0));
        assertThrows(IllegalArgumentException.class, () -> CraftingRules.requiredCrafts(0, 1));
    }

    @Test
    void checksTableDistanceInBlockCoordinates() {
        BlockPos origin = new BlockPos(10, 64, -5);
        assertTrue(CraftingRules.withinRadius(origin, origin, 4.0));
        assertTrue(CraftingRules.withinRadius(origin, new BlockPos(14, 64, -5), 4.0));
        assertTrue(CraftingRules.withinRadius(origin, new BlockPos(10, 68, -5), 4.0));
        assertFalse(CraftingRules.withinRadius(origin, new BlockPos(15, 64, -5), 4.0));
        assertFalse(CraftingRules.withinRadius(origin, new BlockPos(13, 67, -5), 4.0));
        assertFalse(CraftingRules.withinRadius(origin, origin, 0.0));
        assertFalse(CraftingRules.withinRadius(origin, origin, Double.NaN));
    }

    @Test
    void matchesOutputByRecipeIdItemIdOrDisplayName() {
        assertTrue(CraftingRules.matchesOutput("minecraft:iron_ingot", "minecraft:iron_ingot_from_nuggets",
                "minecraft:iron_ingot", "Iron Ingot"));
        assertTrue(CraftingRules.matchesOutput("iron_ingot", "minecraft:iron_ingot_from_nuggets",
                "minecraft:iron_ingot", "Iron Ingot"));
        assertTrue(CraftingRules.matchesOutput("IRON INGOT", "minecraft:iron_ingot_from_nuggets",
                "minecraft:iron_ingot", "Iron Ingot"));
        assertTrue(CraftingRules.matchesOutput("minecraft:iron_ingot_from_nuggets", "minecraft:iron_ingot_from_nuggets",
                "minecraft:iron_ingot", "Iron Ingot"));
        assertTrue(CraftingRules.matchesOutput("iron plate", "gtceu:iron_plate",
                "gtceu:iron_plate", "Iron Plate"));
        assertFalse(CraftingRules.matchesOutput("diamond", "minecraft:iron_ingot_from_nuggets",
                "minecraft:iron_ingot", "Iron Ingot"));
        assertFalse(CraftingRules.matchesOutput("", "minecraft:iron_ingot_from_nuggets",
                "minecraft:iron_ingot", "Iron Ingot"));
        assertFalse(CraftingRules.matchesOutput(null, "minecraft:iron_ingot_from_nuggets",
                "minecraft:iron_ingot", "Iron Ingot"));
    }
}
