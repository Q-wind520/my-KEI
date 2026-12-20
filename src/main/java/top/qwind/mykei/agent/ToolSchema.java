package top.qwind.mykei.agent;

import com.google.gson.JsonObject;

public record ToolSchema(String name, String description, JsonObject parameters) {
}
