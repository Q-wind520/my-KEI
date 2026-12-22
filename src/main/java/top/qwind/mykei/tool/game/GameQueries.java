package top.qwind.mykei.tool.game;

import com.google.gson.JsonObject;
import java.nio.file.Path;

public interface GameQueries {
    record ScreenshotResult(JsonObject data, Path imagePath) {
    }

    JsonObject gameState() throws Exception;

    JsonObject playerState() throws Exception;

    JsonObject inventory() throws Exception;

    JsonObject settings() throws Exception;

    JsonObject currentScreen() throws Exception;

    JsonObject scanWorld(JsonObject args) throws Exception;

    ScreenshotResult screenshot() throws Exception;

    default ScreenshotResult screenshot(boolean includeScreen) throws Exception {
        if (includeScreen) {
            throw new IllegalStateException("Screen screenshots are not supported");
        }
        return screenshot();
    }
}
