package top.qwind.mykei.tool.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Path;

public interface OptionsAccess {
    record OptionChange(JsonElement oldValue, JsonElement newValue, String applyMode) {
    }

    JsonObject snapshot() throws Exception;

    JsonArray catalog() throws Exception;

    OptionChange apply(String key, JsonElement value) throws Exception;

    Path optionsFile();

    default java.util.List<String> keybindConflicts(String key, JsonElement value) throws Exception {
        return java.util.List.of();
    }
}
