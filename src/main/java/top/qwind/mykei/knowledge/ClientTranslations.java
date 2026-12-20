package top.qwind.mykei.knowledge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class ClientTranslations {
    private static volatile Map<String, String> english;
    private static volatile Map<String, String> chinese;

    private ClientTranslations() {
    }

    public static Map<String, String> english() {
        Map<String, String> local = english;
        if (local == null) {
            synchronized (ClientTranslations.class) {
                if (english == null) {
                    english = loadSafe("en_us");
                }
                local = english;
            }
        }
        return local;
    }

    public static Map<String, String> chinese() {
        Map<String, String> local = chinese;
        if (local == null) {
            synchronized (ClientTranslations.class) {
                if (chinese == null) {
                    chinese = loadSafe("zh_cn");
                }
                local = chinese;
            }
        }
        return local;
    }

    public static void reset() {
        english = null;
        chinese = null;
    }

    private static Map<String, String> loadSafe(String code) {
        try {
            return load(code);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static Map<String, String> load(String code) throws IOException {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return Map.of();
        }
        ResourceManager manager = minecraft.getResourceManager();
        if (manager == null) {
            return Map.of();
        }
        Map<ResourceLocation, Resource> resources = manager.listResources("lang",
                location -> location.getPath().endsWith("/" + code + ".json"));
        Map<String, String> merged = new HashMap<>();
        for (Resource resource : resources.values()) {
            try (InputStream in = resource.open();
                 Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed != null && parsed.isJsonObject()) {
                    JsonObject object = parsed.getAsJsonObject();
                    for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                        JsonElement value = entry.getValue();
                        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                            merged.putIfAbsent(entry.getKey(), value.getAsString());
                        }
                    }
                }
            } catch (Exception ignored) {
                // Skip malformed or unreadable lang files from other mods.
            }
        }
        return Map.copyOf(merged);
    }
}
