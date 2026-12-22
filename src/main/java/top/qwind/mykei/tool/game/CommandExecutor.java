package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

@FunctionalInterface
public interface CommandExecutor {
    JsonObject run(String rawCommand) throws Exception;

    default JsonObject runAll(List<String> commands) throws Exception {
        JsonArray results = new JsonArray();
        boolean allSuccess = true;
        for (String command : commands) {
            JsonObject result = run(command);
            results.add(result);
            if (result == null || !result.has("success") || !result.get("success").getAsBoolean()) {
                allSuccess = false;
            }
        }
        JsonObject out = new JsonObject();
        out.add("commands", results);
        out.addProperty("allSuccess", allSuccess);
        return out;
    }
}
