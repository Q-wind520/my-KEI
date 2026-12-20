package top.qwind.mykei.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

public record RecipeEntry(String id, String type, String outputId, String outputName, int outputCount,
                          List<List<RecipeIngredient>> ingredients) {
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
        for (List<RecipeIngredient> slot : ingredients) {
            JsonArray alternatives = new JsonArray();
            for (RecipeIngredient ingredient : slot) {
                JsonObject item = new JsonObject();
                item.addProperty("id", ingredient.id());
                item.addProperty("name", ingredient.name());
                item.addProperty("count", ingredient.count());
                alternatives.add(item);
            }
            slots.add(alternatives);
        }
        out.add("ingredients", slots);
        return out;
    }
}
