package top.qwind.mykei.tool;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.nio.file.Path;
import java.util.List;

public final class ToolResult {
    private static final Gson GSON = new Gson();

    private final boolean ok;
    private final JsonElement data;
    private final String error;
    private final boolean truncated;
    private final List<Path> images;

    private ToolResult(boolean ok, JsonElement data, String error, boolean truncated, List<Path> images) {
        this.ok = ok;
        this.data = data;
        this.error = error;
        this.truncated = truncated;
        this.images = images == null ? List.of() : List.copyOf(images);
    }

    public static ToolResult ok(JsonElement data) {
        return new ToolResult(true, data == null ? JsonNull.INSTANCE : data, null, false, List.of());
    }

    public static ToolResult ok(JsonElement data, List<Path> images) {
        return new ToolResult(true, data == null ? JsonNull.INSTANCE : data, null, false, images);
    }

    public static ToolResult error(String error) {
        return new ToolResult(false, null, error == null || error.isBlank() ? "Unknown error" : error, false, List.of());
    }

    public ToolResult truncatedCopy(int maxChars) {
        String full = toJson();
        int end = Math.max(0, Math.min(maxChars, full.length()));
        return new ToolResult(ok, new JsonPrimitive(full.substring(0, end)), null, true, images);
    }

    public List<Path> images() {
        return images;
    }

    public boolean ok() {
        return ok;
    }

    public JsonElement data() {
        return data;
    }

    public String error() {
        return error;
    }

    public boolean truncated() {
        return truncated;
    }

    public String toJson() {
        JsonObject out = new JsonObject();
        out.addProperty("ok", ok);
        if (data != null) {
            out.add("data", data);
        }
        if (error != null) {
            out.addProperty("error", error);
        }
        out.addProperty("truncated", truncated);
        return GSON.toJson(out);
    }
}
