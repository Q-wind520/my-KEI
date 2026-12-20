package top.qwind.mykei.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

public record ItemEntry(String id, String name, String modId, List<String> tags, int maxStack) {
    public ItemEntry {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }

    public int score(String query) {
        return SearchUtils.score(query, id, name, modId, String.join(" ", tags));
    }

    public JsonObject toJson() {
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("name", name);
        out.addProperty("modId", modId);
        JsonArray tagArray = new JsonArray();
        tags.forEach(tagArray::add);
        out.add("tags", tagArray);
        out.addProperty("maxStack", maxStack);
        return out;
    }
}
