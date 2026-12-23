package top.qwind.mykei.knowledge;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RecipeIndexTest {
    private static List<RecipeIngredient> slot(String id, String name) {
        return List.of(new RecipeIngredient(id, name, 1));
    }

    private static List<RecipeIngredient> any(String... idsAndNames) {
        java.util.ArrayList<RecipeIngredient> list = new java.util.ArrayList<>();
        for (int i = 0; i < idsAndNames.length; i += 2) {
            list.add(new RecipeIngredient(idsAndNames[i], idsAndNames[i + 1], 1));
        }
        return list;
    }

    private static RecipeEntry entry(String id, String type, String outId, String outName, int outCount,
                                     List<List<RecipeIngredient>> ingredients) {
        return new RecipeEntry(id, type, outId, outName, outCount, ingredients);
    }

    private static RecipeIndex index() {
        return new RecipeIndex(List.of(
                entry("minecraft:iron_ingot_from_smelting", "smelting", "minecraft:iron_ingot", "Iron Ingot", 1,
                        List.of(slot("minecraft:raw_iron", "Raw Iron"))),
                entry("minecraft:iron_pickaxe", "crafting", "minecraft:iron_pickaxe", "Iron Pickaxe", 1,
                        List.of(slot("minecraft:iron_ingot", "Iron Ingot"), slot("minecraft:iron_ingot", "Iron Ingot"),
                                slot("minecraft:iron_ingot", "Iron Ingot"), slot("minecraft:stick", "Stick"),
                                slot("minecraft:stick", "Stick"))),
                entry("minecraft:diamond_pickaxe", "crafting", "minecraft:diamond_pickaxe", "Diamond Pickaxe", 1,
                        List.of(slot("minecraft:diamond", "Diamond"), slot("minecraft:diamond", "Diamond"),
                                slot("minecraft:diamond", "Diamond"), slot("minecraft:stick", "Stick"),
                                slot("minecraft:stick", "Stick"))),
                entry("minecraft:stick", "crafting", "minecraft:stick", "Stick", 4,
                        List.of(slot("minecraft:oak_planks", "Oak Planks"), slot("minecraft:oak_planks", "Oak Planks"))),
                entry("minecraft:oak_planks", "crafting", "minecraft:oak_planks", "Oak Planks", 4,
                        List.of(slot("minecraft:oak_log", "Oak Log"))),
                entry("example:mixed", "crafting", "example:mixed", "Mixed", 1,
                        List.of(any("minecraft:oak_log", "Oak Log", "minecraft:oak_planks", "Oak Planks"),
                                slot("minecraft:oak_log", "Oak Log")))
        ));
    }

    @Test
    void findsRecipesByOutputAndLimits() {
        RecipeIndex index = index();
        List<RecipeEntry> iron = index.findByOutput("iron ingot", 5);
        assertEquals("minecraft:iron_ingot_from_smelting", iron.get(0).id());
        assertEquals("minecraft:diamond_pickaxe", index.findByOutput("diamond pickaxe", 5).get(0).id());
        List<RecipeEntry> pickaxes = index.findByOutput("pickaxe", 1);
        assertEquals(1, pickaxes.size());
        assertTrue(index.findByOutput("nothing-xyz", 5).isEmpty());
        assertEquals(0, index.findByOutput("iron", 0).size());
    }

    @Test
    void findsRecipesUsingIngredient() {
        RecipeIndex index = index();
        List<String> stickUsers = index.findByIngredient("stick", 10).stream().map(RecipeEntry::id).toList();
        assertTrue(stickUsers.contains("minecraft:iron_pickaxe"));
        assertTrue(stickUsers.contains("minecraft:diamond_pickaxe"));
        assertEquals("minecraft:iron_ingot_from_smelting", index.findByIngredient("raw iron", 5).get(0).id());
        List<String> logUsers = index.findByIngredient("minecraft:oak_log", 10).stream().map(RecipeEntry::id).toList();
        assertTrue(logUsers.contains("minecraft:oak_planks"));
        assertTrue(logUsers.contains("example:mixed"));
    }

    @Test
    void findsCraftableRecipesFromInventoryCounts() {
        RecipeIndex index = index();
        assertTrue(index.findCraftable(Map.of(), 10).isEmpty());
        assertEquals(List.of("minecraft:oak_planks"),
                index.findCraftable(Map.of("minecraft:oak_log", 1), 10).stream().map(RecipeEntry::id).toList());
        assertTrue(index.findCraftable(Map.of("minecraft:oak_planks", 1), 10).isEmpty());
        assertEquals(List.of("minecraft:stick"),
                index.findCraftable(Map.of("minecraft:oak_planks", 2), 10).stream().map(RecipeEntry::id).toList());
        assertEquals(List.of("minecraft:iron_pickaxe"),
                index.findCraftable(Map.of("minecraft:iron_ingot", 3, "minecraft:stick", 2), 10)
                        .stream().map(RecipeEntry::id).toList());
        assertEquals(List.of("minecraft:diamond_pickaxe"),
                index.findCraftable(Map.of("minecraft:diamond", 3, "minecraft:stick", 2), 10)
                        .stream().map(RecipeEntry::id).toList());
        List<String> mixed = index.findCraftable(Map.of("minecraft:oak_log", 1, "minecraft:oak_planks", 1), 10)
                .stream().map(RecipeEntry::id).toList();
        assertTrue(mixed.contains("example:mixed"));
        assertTrue(index.findCraftable(Map.of("minecraft:iron_ingot", 3, "minecraft:stick", 2), 1).size() == 1);
    }

    @Test
    void recipeEntryJsonContainsOutputAndIngredients() {
        RecipeEntry entry = index().all().get(0);
        JsonObject json = entry.toJson();
        assertEquals("minecraft:iron_ingot", json.getAsJsonObject("output").get("id").getAsString());
        assertEquals(1, json.getAsJsonObject("output").get("count").getAsInt());
        assertEquals(1, json.getAsJsonArray("ingredients").size());
        assertEquals("minecraft:raw_iron", json.getAsJsonArray("ingredients").get(0).getAsJsonArray().get(0)
                .getAsJsonObject().get("id").getAsString());
        assertEquals(1, json.getAsJsonArray("ingredientAlternativeCounts").get(0).getAsInt());
    }

    @Test
    void recipeJsonCapsLongAlternativeListsButReportsFullCounts() {
        java.util.ArrayList<RecipeIngredient> many = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            many.add(new RecipeIngredient("example:tool_" + i, "Tool " + i, 1));
        }
        RecipeEntry entry = entry("example:big", "crafting", "example:output", "Output", 1,
                List.of(slot("gtceu:steel_plate", "Steel Plate"),
                        slot("gtceu:steel_plate", "Steel Plate"), many));
        JsonObject json = entry.toJson();
        var ingredients = json.getAsJsonArray("ingredients");
        assertEquals(3, ingredients.size());
        assertEquals(1, ingredients.get(0).getAsJsonArray().size());
        assertEquals(4, ingredients.get(2).getAsJsonArray().size());
        assertEquals("example:tool_0",
                ingredients.get(2).getAsJsonArray().get(0).getAsJsonObject().get("id").getAsString());
        var counts = json.getAsJsonArray("ingredientAlternativeCounts");
        assertEquals(1, counts.get(0).getAsInt());
        assertEquals(12, counts.get(2).getAsInt());
        assertTrue(json.has("ingredientsNote"));
        assertTrue(json.toString().length() < 1200);
    }
}
