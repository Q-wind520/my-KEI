package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;

@FunctionalInterface
public interface CommandExecutor {
    JsonObject run(String rawCommand) throws Exception;
}
