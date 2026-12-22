package top.qwind.mykei.tool.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Path;

public interface ForgeConfigAccess {
    JsonArray list() throws Exception;

    JsonObject describe(String mod, String type, String path) throws Exception;

    default JsonObject describeRaw(String mod, String type, String path) throws Exception {
        return describe(mod, type, path);
    }

    JsonObject setValue(String mod, String type, String path, JsonElement value) throws Exception;

    JsonObject restoreValue(String mod, String type, String path, JsonElement oldValue) throws Exception;

    Path fileOf(String mod, String type) throws Exception;
}
