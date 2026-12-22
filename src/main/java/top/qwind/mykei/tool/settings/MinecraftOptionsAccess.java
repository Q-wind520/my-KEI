package top.qwind.mykei.tool.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.Options;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraftforge.fml.loading.FMLPaths;
import top.qwind.mykei.tool.settings.OptionSpec.OptionType;
import top.qwind.mykei.util.KeiThreads;

public final class MinecraftOptionsAccess implements OptionsAccess {
    private record Binding(OptionSpec spec, Supplier<JsonElement> reader, Consumer<JsonElement> writer,
                           Runnable afterSave) {
    }

    @Override
    public JsonObject snapshot() throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.options == null) {
                throw new IllegalStateException("Minecraft options are not available");
            }
            JsonObject out = new JsonObject();
            for (Binding binding : bindings(minecraft.options, minecraft)) {
                out.add(binding.spec().key(), binding.reader().get());
            }
            return out;
        });
    }

    @Override
    public JsonArray catalog() throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.options == null) {
                throw new IllegalStateException("Minecraft options are not available");
            }
            JsonArray out = new JsonArray();
            for (Binding binding : bindings(minecraft.options, minecraft)) {
                out.add(specJson(binding.spec()));
            }
            return out;
        });
    }

    @Override
    public OptionChange apply(String key, JsonElement value) throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.options == null) {
                throw new IllegalStateException("Minecraft options are not available");
            }
            Binding found = null;
            for (Binding binding : bindings(minecraft.options, minecraft)) {
                if (binding.spec().key().equals(key)) {
                    found = binding;
                    break;
                }
            }
            if (found == null) {
                throw new IllegalArgumentException("Unknown option: " + key);
            }
            JsonElement oldValue = found.reader().get();
            JsonElement normalized = OptionSpec.validate(found.spec(), value);
            found.writer().accept(normalized);
            minecraft.options.save();
            if (found.afterSave() != null) {
                found.afterSave().run();
            }
            JsonElement readBack = found.reader().get();
            if (!equivalent(found.spec(), normalized, readBack)) {
                throw new IllegalStateException("Option '" + key + "' did not apply (expected "
                        + normalized + ", got " + readBack + ")");
            }
            return new OptionChange(oldValue, normalized, found.spec().applyMode());
        });
    }

    @Override
    public Path optionsFile() {
        return FMLPaths.GAMEDIR.get().resolve("options.txt");
    }

    @Override
    public List<String> keybindConflicts(String key, JsonElement value) throws Exception {
        return KeiThreads.callClient(() -> {
            List<String> conflicts = new ArrayList<>();
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null || minecraft.options == null || minecraft.options.keyMappings == null
                    || value == null || !value.isJsonPrimitive()) {
                return conflicts;
            }
            String incoming = value.getAsString();
            if ("none".equals(incoming) || "key.keyboard.unknown".equals(incoming)) {
                return conflicts;
            }
            for (KeyMapping mapping : minecraft.options.keyMappings) {
                if (mapping == null || mapping.getName() == null) {
                    continue;
                }
                String mappingName = mapping.getName();
                String mappingKey = mappingName.startsWith("key.") ? mappingName : "key." + mappingName;
                if (mappingKey.equals(key)) {
                    continue;
                }
                InputConstants.Key current = mapping.getKey();
                String name = current == null ? "" : current.getName();
                if (incoming.equals(name)) {
                    conflicts.add(mappingName);
                }
            }
            return conflicts;
        });
    }

    private static boolean equivalent(OptionSpec spec, JsonElement expected, JsonElement actual) {
        if (expected == null || actual == null) {
            return expected == actual;
        }
        if (spec.type() == OptionType.DOUBLE && expected.isJsonPrimitive() && actual.isJsonPrimitive()) {
            return Math.abs(expected.getAsDouble() - actual.getAsDouble()) < 1e-6;
        }
        return expected.equals(actual);
    }

    private static JsonObject specJson(OptionSpec spec) {
        JsonObject out = new JsonObject();
        out.addProperty("key", spec.key());
        out.addProperty("category", spec.category());
        out.addProperty("type", spec.type().name());
        if (spec.min() != null) {
            out.addProperty("min", spec.min());
        }
        if (spec.max() != null) {
            out.addProperty("max", spec.max());
        }
        if (!spec.enumValues().isEmpty()) {
            JsonArray values = new JsonArray();
            for (String value : spec.enumValues()) {
                values.add(value);
            }
            out.add("values", values);
        }
        out.addProperty("apply", spec.applyMode());
        out.addProperty("description", spec.description());
        return out;
    }

    private static List<Binding> bindings(Options options, Minecraft minecraft) {
        List<Binding> list = new ArrayList<>();
        addInt(list, "renderDistance", "video", options.renderDistance(), 2, 32, "live", null,
                "Client render distance in chunks");
        addInt(list, "simulationDistance", "video", options.simulationDistance(), 5, 32, "live", null,
                "Simulation distance in chunks");
        addDouble(list, "entityDistanceScaling", "video", options.entityDistanceScaling(), 0.5, 5.0, "live", null,
                "Entity distance scaling");
        addInt(list, "framerateLimit", "video", options.framerateLimit(), 10, 260, "live", null,
                "Maximum framerate");
        addInt(list, "fov", "video", options.fov(), 30, 110, "live", null, "Field of view");
        addDouble(list, "fovEffectScale", "video", options.fovEffectScale(), 0.0, 1.0, "live", null,
                "FOV effect scale");
        addDouble(list, "gamma", "video", options.gamma(), 0.0, 1.0, "live", null, "Brightness / gamma");
        addDouble(list, "glintSpeed", "video", options.glintSpeed(), 0.0, 1.0, "live", null,
                "Glint speed");
        addInt(list, "guiScale", "video", options.guiScale(), 0, 3, "live", minecraft::resizeDisplay,
                "GUI scale (0 = auto)");
        addEnum(list, "graphicsMode", "video", options.graphicsMode(), GraphicsStatus.class, "live", null,
                "Graphics quality mode");
        addEnum(list, "particles", "video", options.particles(), ParticleStatus.class, "live", null,
                "Particle settings");
        addEnum(list, "prioritizeChunkUpdates", "video", options.prioritizeChunkUpdates(),
                PrioritizeChunkUpdates.class, "live", null, "Chunk update priority");
        addInt(list, "mipmapLevels", "video", options.mipmapLevels(), 0, 4, "live", null, "Mipmap levels");
        addInt(list, "biomeBlendRadius", "video", options.biomeBlendRadius(), 0, 7, "live", null,
                "Biome blend radius");
        addBool(list, "bobView", "video", options.bobView(), "live", null, "View bobbing");
        addBool(list, "enableVsync", "video", options.enableVsync(), "live", null, "Enable VSync");
        addBool(list, "entityShadows", "video", options.entityShadows(), "live", null, "Entity shadows");
        addBool(list, "fullscreen", "video", options.fullscreen(), "reload", () -> {
            if (minecraft.getWindow().isFullscreen() != options.fullscreen().get()) {
                minecraft.getWindow().toggleFullScreen();
            }
        }, "Fullscreen window");
        addBool(list, "showAutosaveIndicator", "video", options.showAutosaveIndicator(), "live", null,
                "Show autosave indicator");

        addDouble(list, "sensitivity", "mouse", options.sensitivity(), 0.0, 1.0, "live", null,
                "Mouse sensitivity");
        addBool(list, "invertYMouse", "mouse", options.invertYMouse(), "live", null, "Invert mouse Y");
        addBool(list, "rawMouseInput", "mouse", options.rawMouseInput(), "live", null, "Raw mouse input");
        addBool(list, "touchscreen", "mouse", options.touchscreen(), "live", null, "Touchscreen mode");

        addString(list, "soundDevice", "sound", options.soundDevice(), "live", null, "Audio output device");
        addEnum(list, "narrator", "sound", options.narrator(), NarratorStatus.class, "live", null,
                "Narrator mode");
        addBool(list, "showSubtitles", "sound", options.showSubtitles(), "live", null, "Show subtitles");
        for (SoundSource source : SoundSource.values()) {
            addDouble(list, "volume." + source.getName(), "sound",
                    options.getSoundSourceOptionInstance(source), 0.0, 1.0, "live", null,
                    "Volume for " + source.getName());
        }

        addEnum(list, "chatVisibility", "chat", options.chatVisibility(), ChatVisiblity.class, "live", null,
                "Chat visibility");
        addDouble(list, "chatOpacity", "chat", options.chatOpacity(), 0.0, 1.0, "live", null,
                "Chat background opacity");
        addDouble(list, "textBackgroundOpacity", "chat", options.textBackgroundOpacity(), 0.0, 1.0, "live", null,
                "Text background opacity");
        addBool(list, "chatLinks", "chat", options.chatLinks(), "live", null, "Allow chat links");
        addBool(list, "chatLinksPrompt", "chat", options.chatLinksPrompt(), "live", null,
                "Prompt on chat links");
        addBool(list, "reducedDebugInfo", "chat", options.reducedDebugInfo(), "live", null,
                "Reduced debug info");
        addBool(list, "autoSuggestions", "chat", options.autoSuggestions(), "live", null,
                "Command auto suggestions");
        addBool(list, "onlyShowSecureChat", "chat", options.onlyShowSecureChat(), "live", null,
                "Only show secure chat");
        addBool(list, "backgroundForChatOnly", "chat", options.backgroundForChatOnly(), "live", null,
                "Chat background only");

        addBool(list, "autoJump", "misc", options.autoJump(), "live", null, "Auto jump");
        addEnum(list, "mainHand", "misc", options.mainHand(), HumanoidArm.class, "live", null, "Main hand");
        addEnum(list, "attackIndicator", "misc", options.attackIndicator(), AttackIndicatorStatus.class, "live", null,
                "Attack indicator");
        addBool(list, "highContrast", "misc", options.highContrast(), "live", null, "High contrast");
        addBool(list, "realmsNotifications", "misc", options.realmsNotifications(), "live", null,
                "Realms notifications");
        addBool(list, "allowServerListing", "misc", options.allowServerListing(), "live", null,
                "Allow server listing");
        list.add(new Binding(new OptionSpec("pauseOnLostFocus", "misc", OptionType.BOOL, null, null, null, "live",
                "Pause on lost focus"),
                () -> new JsonPrimitive(options.pauseOnLostFocus),
                value -> options.pauseOnLostFocus = value.getAsBoolean(), null));
        list.add(new Binding(new OptionSpec("hideGui", "misc", OptionType.BOOL, null, null, null, "live",
                "Hide HUD / GUI"),
                () -> new JsonPrimitive(options.hideGui),
                value -> options.hideGui = value.getAsBoolean(), null));
        list.add(new Binding(new OptionSpec("language", "misc", OptionType.STRING, null, null, null, "reload",
                "Client language code, e.g. en_us or zh_cn"),
                () -> new JsonPrimitive(options.languageCode == null ? "en_us" : options.languageCode),
                value -> {
                    String code = value.getAsString().trim().toLowerCase(Locale.ROOT);
                    if (!code.matches("[a-z]{2,3}(_[a-z]{2,3})?")) {
                        throw new IllegalArgumentException("Invalid language code: " + code);
                    }
                    options.languageCode = code;
                    minecraft.getLanguageManager().setSelected(code);
                },
                () -> minecraft.reloadResourcePacks()));

        if (options.keyMappings != null) {
            for (KeyMapping mapping : options.keyMappings) {
                if (mapping == null || mapping.getName() == null) {
                    continue;
                }
                String mappingName = mapping.getName();
                String key = mappingName.startsWith("key.") ? mappingName : "key." + mappingName;
                OptionSpec spec = new OptionSpec(key, "controls", OptionType.KEYBIND, null, null, null, "live",
                        "Key binding: " + mappingName);
                list.add(new Binding(spec,
                        () -> {
                            InputConstants.Key current = mapping.getKey();
                            String name = current == null ? "" : current.getName();
                            if (name == null || name.isBlank() || "key.keyboard.unknown".equals(name)) {
                                return new JsonPrimitive("none");
                            }
                            return new JsonPrimitive(name);
                        },
                        value -> {
                            String raw = value.getAsString();
                            if ("none".equals(raw)) {
                                mapping.setKey(InputConstants.UNKNOWN);
                            } else {
                                mapping.setKey(InputConstants.getKey(raw));
                            }
                        },
                        KeyMapping::resetMapping));
            }
        }
        return list;
    }

    private static void addInt(List<Binding> list, String key, String category, OptionInstance<Integer> option,
                               int min, int max, String apply, Runnable afterSave, String description) {
        OptionSpec spec = new OptionSpec(key, category, OptionType.INT, null, (double) min, (double) max,
                apply, description);
        list.add(new Binding(spec, () -> new JsonPrimitive(option.get()),
                value -> option.set(value.getAsInt()), afterSave));
    }

    private static void addDouble(List<Binding> list, String key, String category, OptionInstance<Double> option,
                                  double min, double max, String apply, Runnable afterSave, String description) {
        OptionSpec spec = new OptionSpec(key, category, OptionType.DOUBLE, null, min, max, apply, description);
        list.add(new Binding(spec, () -> new JsonPrimitive(option.get()),
                value -> option.set(value.getAsDouble()), afterSave));
    }

    private static void addBool(List<Binding> list, String key, String category, OptionInstance<Boolean> option,
                                String apply, Runnable afterSave, String description) {
        OptionSpec spec = new OptionSpec(key, category, OptionType.BOOL, null, null, null, apply, description);
        list.add(new Binding(spec, () -> new JsonPrimitive(option.get()),
                value -> option.set(value.getAsBoolean()), afterSave));
    }

    private static void addString(List<Binding> list, String key, String category, OptionInstance<String> option,
                                  String apply, Runnable afterSave, String description) {
        OptionSpec spec = new OptionSpec(key, category, OptionType.STRING, null, null, null, apply, description);
        list.add(new Binding(spec, () -> new JsonPrimitive(option.get() == null ? "" : option.get()),
                value -> option.set(value.getAsString()), afterSave));
    }

    private static <E extends Enum<E>> void addEnum(List<Binding> list, String key, String category,
                                                    OptionInstance<E> option, Class<E> enumType, String apply,
                                                    Runnable afterSave, String description) {
        List<String> values = Arrays.stream(enumType.getEnumConstants()).map(Enum::name).toList();
        OptionSpec spec = new OptionSpec(key, category, OptionType.ENUM, values, null, null, apply, description);
        list.add(new Binding(spec, () -> new JsonPrimitive(option.get().name()),
                value -> option.set(Enum.valueOf(enumType, value.getAsString())), afterSave));
    }
}
