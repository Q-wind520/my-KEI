package top.qwind.mykei.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

public record ItemEntry(String id, String name, String modId, List<String> tags, int maxStack, List<String> names) {
    public ItemEntry {
        tags = tags == null ? List.of() : List.copyOf(tags);
        names = names == null || names.isEmpty()
                ? List.of(name == null ? "" : name)
                : List.copyOf(names);
    }

    public ItemEntry(String id, String name, String modId, List<String> tags, int maxStack) {
        this(id, name, modId, tags, maxStack, List.of(name == null ? "" : name));
    }

    public int score(String query) {
        List<String> fields = new ArrayList<>();
        fields.add(id);
        fields.add(modId);
        fields.add(String.join(" ", tags));
        fields.addAll(names);
        return SearchUtils.score(query, fields.toArray(String[]::new));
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
        JsonArray nameArray = new JsonArray();
        names.forEach(nameArray::add);
        out.add("names", nameArray);
        return out;
    }
}
