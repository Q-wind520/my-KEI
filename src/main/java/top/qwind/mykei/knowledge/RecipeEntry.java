package top.qwind.mykei.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

public record RecipeEntry(String id, String type, String outputId, String outputName, int outputCount,
                          List<List<RecipeIngredient>> ingredients) {
    public static final int MAX_ALTERNATIVES_PER_SLOT = 4;

    public RecipeEntry {
        ingredients = ingredients == null ? List.of()
                : ingredients.stream().map(slot -> slot == null ? List.<RecipeIngredient>of() : List.copyOf(slot)).toList();
    }

    public JsonObject toJson() {
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("type", type);
        JsonObject output = new JsonObject();
        output.addProperty("id", outputId);
        output.addProperty("name", outputName);
        output.addProperty("count", outputCount);
        out.add("output", output);
        JsonArray slots = new JsonArray();
        JsonArray alternativeCounts = new JsonArray();
        boolean capped = false;
        for (List<RecipeIngredient> slot : ingredients) {
            JsonArray alternatives = new JsonArray();
            int limit = Math.min(slot.size(), MAX_ALTERNATIVES_PER_SLOT);
            for (int i = 0; i < limit; i++) {
                RecipeIngredient ingredient = slot.get(i);
                JsonObject item = new JsonObject();
                item.addProperty("id", ingredient.id());
                item.addProperty("name", ingredient.name());
                item.addProperty("count", ingredient.count());
                alternatives.add(item);
            }
            slots.add(alternatives);
            alternativeCounts.add(slot.size());
            if (slot.size() > MAX_ALTERNATIVES_PER_SLOT) {
                capped = true;
            }
        }
        out.add("ingredients", slots);
        out.add("ingredientAlternativeCounts", alternativeCounts);
        if (capped) {
            out.addProperty("ingredientsNote", "Each ingredient slot lists at most "
                    + MAX_ALTERNATIVES_PER_SLOT + " example alternatives; ingredientAlternativeCounts "
                    + "gives the total number of accepted items for that slot (any matching alternative works).");
        }
        return out;
    }
}
