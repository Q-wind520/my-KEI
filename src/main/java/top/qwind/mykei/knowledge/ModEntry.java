package top.qwind.mykei.knowledge;

import com.google.gson.JsonObject;

public record ModEntry(String id, String name, String version, String description) {
    public int score(String query) {
        return SearchUtils.score(query, id, name, description);
    }

    public JsonObject toJson() {
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("name", name);
        out.addProperty("version", version);
        if (description != null && !description.isBlank()) {
            out.addProperty("description", description);
        }
        return out;
    }
}
