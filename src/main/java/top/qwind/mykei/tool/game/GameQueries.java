package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;

public interface GameQueries {
    JsonObject gameState() throws Exception;

    JsonObject playerState() throws Exception;

    JsonObject inventory() throws Exception;

    JsonObject settings() throws Exception;

    JsonObject currentScreen() throws Exception;

    JsonObject scanWorld(JsonObject args) throws Exception;
}
