package top.qwind.mykei.action;

import com.google.gson.JsonObject;

public interface InputActions {
    JsonObject mouseMove(int x, int y) throws Exception;

    JsonObject click(int x, int y, String button) throws Exception;

    JsonObject key(String keyName, String action, int modifiers) throws Exception;

    JsonObject scroll(int x, int y, double delta) throws Exception;

    JsonObject typeText(String text) throws Exception;

    default void releaseAll() {
    }
}
