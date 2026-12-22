package top.qwind.mykei.tool.settings;

import com.google.gson.JsonElement;

public record SettingChange(String target, String key, JsonElement oldValue, JsonElement newValue, String applyMode) {
}
