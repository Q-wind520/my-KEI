package top.qwind.mykei.tool.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import top.qwind.mykei.client.KeiScreen;
import top.qwind.mykei.client.ScreenCaptureService;
import top.qwind.mykei.knowledge.ClientTranslations;
import top.qwind.mykei.tool.settings.MinecraftOptionsAccess;
import top.qwind.mykei.util.KeiThreads;

public final class MinecraftGameQueries implements GameQueries {
    private final Path gameDir;

    public MinecraftGameQueries(Path gameDir) {
        this.gameDir = gameDir;
    }

    @Override
    public JsonObject gameState() throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            ClientLevel level = minecraft.level;
            LocalPlayer player = minecraft.player;
            if (level == null || player == null) {
                throw new IllegalStateException("Player is not in a world");
            }
            JsonObject out = new JsonObject();
            out.addProperty("dimension", level.dimension().location().toString());
            long dayTime = level.getDayTime();
            out.addProperty("dayTime", dayTime % 24000L);
            out.addProperty("day", dayTime / 24000L);
            out.addProperty("gameTime", level.getGameTime());
            out.addProperty("raining", level.isRaining());
            out.addProperty("thundering", level.isThundering());
            out.addProperty("difficulty", level.getLevelData().getDifficulty().getKey());
            out.addProperty("playerCount", level.players().size());
            String biome = level.getBiome(player.blockPosition()).unwrapKey()
                    .map(key -> key.location().toString()).orElse("unknown");
            out.addProperty("biome", biome);
            return out;
        });
    }

    @Override
    public JsonObject playerState() throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            ClientLevel level = minecraft.level;
            LocalPlayer player = minecraft.player;
            if (level == null || player == null) {
                throw new IllegalStateException("Player is not in a world");
            }
            JsonObject out = new JsonObject();
            out.addProperty("name", player.getScoreboardName());
            out.addProperty("uuid", player.getUUID().toString());
            out.addProperty("dimension", level.dimension().location().toString());
            JsonObject position = new JsonObject();
            position.addProperty("x", round(player.getX(), 2));
            position.addProperty("y", round(player.getY(), 2));
            position.addProperty("z", round(player.getZ(), 2));
            out.add("position", position);
            JsonObject blockPos = new JsonObject();
            BlockPos bp = player.blockPosition();
            blockPos.addProperty("x", bp.getX());
            blockPos.addProperty("y", bp.getY());
            blockPos.addProperty("z", bp.getZ());
            out.add("blockPosition", blockPos);
            out.addProperty("health", player.getHealth());
            out.addProperty("maxHealth", player.getMaxHealth());
            out.addProperty("absorption", player.getAbsorptionAmount());
            out.addProperty("food", player.getFoodData().getFoodLevel());
            out.addProperty("saturation", player.getFoodData().getSaturationLevel());
            out.addProperty("experienceLevel", player.experienceLevel);
            out.addProperty("experienceProgress", player.experienceProgress);
            out.addProperty("gameMode", minecraft.gameMode == null ? "unknown" : minecraft.gameMode.getPlayerMode().getName());
            out.addProperty("facing", player.getDirection().getName());
            out.addProperty("yaw", player.getYRot());
            out.addProperty("pitch", player.getXRot());
            out.addProperty("crouching", player.isCrouching());
            out.addProperty("sprinting", player.isSprinting());
            out.addProperty("inWater", player.isInWater());
            out.addProperty("passenger", player.isPassenger());
            out.addProperty("sleeping", player.isSleeping());
            addItem(out, "mainHand", player.getMainHandItem());
            addItem(out, "offHand", player.getOffhandItem());
            JsonArray armor = new JsonArray();
            for (ItemStack stack : player.getArmorSlots()) {
                JsonObject item = itemSummary(stack);
                if (item != null) {
                    armor.add(item);
                }
            }
            out.add("armor", armor);
            HitResult hit = minecraft.hitResult;
            if (hit instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK) {
                BlockHitResult bhr = blockHit;
                BlockPos target = bhr.getBlockPos();
                BlockState state = level.getBlockState(target);
                JsonObject lookingAt = new JsonObject();
                lookingAt.addProperty("type", "block");
                lookingAt.addProperty("id", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
                JsonObject pos = new JsonObject();
                pos.addProperty("x", target.getX());
                pos.addProperty("y", target.getY());
                pos.addProperty("z", target.getZ());
                lookingAt.add("pos", pos);
                out.add("lookingAt", lookingAt);
            }
            return out;
        });
    }

    @Override
    public JsonObject inventory() throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            if (player == null) {
                throw new IllegalStateException("Player is not in a world");
            }
            JsonObject out = new JsonObject();
            out.addProperty("selectedSlot", player.getInventory().selected);
            addItem(out, "selectedItem", player.getInventory().getSelected());
            JsonArray items = new JsonArray();
            for (int i = 0; i < player.getInventory().items.size(); i++) {
                ItemStack stack = player.getInventory().items.get(i);
                JsonObject item = itemSummary(stack);
                if (item != null) {
                    item.addProperty("slot", i);
                    item.addProperty("region", i <= 8 ? "hotbar" : "main");
                    items.add(item);
                }
            }
            int[] armorSlots = {36, 37, 38, 39};
            int[] armorIndices = {3, 2, 1, 0};
            for (int i = 0; i < armorSlots.length; i++) {
                ItemStack stack = player.getInventory().getArmor(armorIndices[i]);
                JsonObject item = itemSummary(stack);
                if (item != null) {
                    item.addProperty("slot", armorSlots[i]);
                    item.addProperty("region", "armor");
                    items.add(item);
                }
            }
            JsonObject offhand = itemSummary(player.getInventory().offhand.get(0));
            if (offhand != null) {
                offhand.addProperty("slot", 40);
                offhand.addProperty("region", "offhand");
                items.add(offhand);
            }
            out.add("items", items);
            return out;
        });
    }

    @Override
    public JsonObject settings() throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            Options options = minecraft.options;
            JsonObject out = new JsonObject();
            out.addProperty("language", options.languageCode);
            out.addProperty("renderDistance", options.renderDistance().get());
            out.addProperty("simulationDistance", options.simulationDistance().get());
            out.addProperty("entityDistanceScaling", options.entityDistanceScaling().get());
            out.addProperty("fov", options.fov().get());
            out.addProperty("guiScale", options.guiScale().get());
            out.addProperty("graphicsMode", options.graphicsMode().get().name());
            out.addProperty("particles", options.particles().get().name());
            out.addProperty("sensitivity", options.sensitivity().get());
            out.addProperty("autoJump", options.autoJump().get());
            out.addProperty("invertYMouse", options.invertYMouse().get());
            out.addProperty("narrator", options.narrator().get().name());
            out.addProperty("chatVisibility", options.chatVisibility().get().name());
            out.addProperty("mainHand", options.mainHand().get().name());
            out.addProperty("pauseOnLostFocus", options.pauseOnLostFocus);
            out.addProperty("hideGui", options.hideGui);
            JsonObject volumes = new JsonObject();
            for (SoundSource source : SoundSource.values()) {
                volumes.addProperty(source.getName(), round(options.getSoundSourceVolume(source), 2));
            }
            out.add("volumes", volumes);
            try {
                MinecraftOptionsAccess access = new MinecraftOptionsAccess();
                out.add("options", access.snapshot());
                out.add("catalog", access.catalog());
            } catch (Exception e) {
                out.addProperty("optionsError", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
            return out;
        });
    }

    @Override
    public JsonObject currentScreen() throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            Screen screen = minecraft.screen;
            JsonObject out = new JsonObject();
            if (screen == null) {
                out.addProperty("readable", true);
                out.addProperty("screen", "none");
                return out;
            }
            if (screen instanceof KeiScreen) {
                out.addProperty("readable", false);
                out.addProperty("reason", "own_ui");
                out.addProperty("screen", "KEI OS");
                return out;
            }
            out.addProperty("readable", true);
            out.addProperty("screen", screen.getClass().getSimpleName());
            out.addProperty("title", screen.getTitle().getString());
            return out;
        });
    }

    @Override
    public JsonObject scanWorld(JsonObject args) throws Exception {
        return KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            ClientLevel level = minecraft.level;
            LocalPlayer player = minecraft.player;
            if (level == null || player == null) {
                throw new IllegalStateException("Player is not in a world");
            }
            int radius = args != null && args.has("radius") ? args.get("radius").getAsInt() : 8;
            radius = Math.max(1, Math.min(16, radius));
            String filter = args != null && args.has("filter") && !args.get("filter").isJsonNull()
                    ? args.get("filter").getAsString().trim().toLowerCase(Locale.ROOT) : "";
            Map<String, String> english = filter.isEmpty() ? Map.of() : ClientTranslations.english();
            Map<String, String> chinese = filter.isEmpty() ? Map.of() : ClientTranslations.chinese();
            boolean includeEntities = args == null || !args.has("includeEntities") || args.get("includeEntities").getAsBoolean();
            BlockPos center = player.blockPosition();

            JsonObject out = new JsonObject();
            JsonArray centerArr = new JsonArray();
            centerArr.add(center.getX());
            centerArr.add(center.getY());
            centerArr.add(center.getZ());
            out.add("center", centerArr);
            out.addProperty("radius", radius);
            if (!filter.isEmpty()) {
                out.addProperty("filter", filter);
            }

            Map<Block, Integer> counts = new HashMap<>();
            Map<Block, String> ids = new HashMap<>();
            Map<Block, String> names = new HashMap<>();
            JsonArray matches = new JsonArray();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        BlockPos pos = center.offset(dx, dy, dz);
                        BlockState state = level.getBlockState(pos);
                        if (state.isAir()) {
                            continue;
                        }
                        Block block = state.getBlock();
                        if (!filter.isEmpty()) {
                            String id = ids.computeIfAbsent(block, b -> BuiltInRegistries.BLOCK.getKey(b).toString());
                            String name = names.computeIfAbsent(block, b -> {
                                String key = b.getDescriptionId();
                                String current = b.getName().getString().toLowerCase(Locale.ROOT);
                                String en = english.getOrDefault(key, "").toLowerCase(Locale.ROOT);
                                String zh = chinese.getOrDefault(key, "").toLowerCase(Locale.ROOT);
                                return (current + " " + en + " " + zh).trim();
                            });
                            if (!id.toLowerCase(Locale.ROOT).contains(filter) && !name.contains(filter)) {
                                continue;
                            }
                            if (matches.size() < 50) {
                                JsonObject match = new JsonObject();
                                match.addProperty("id", id);
                                JsonObject p = new JsonObject();
                                p.addProperty("x", pos.getX());
                                p.addProperty("y", pos.getY());
                                p.addProperty("z", pos.getZ());
                                match.add("pos", p);
                                matches.add(match);
                            }
                        }
                        counts.merge(block, 1, Integer::sum);
                    }
                }
            }

            List<Map.Entry<Block, Integer>> sorted = new ArrayList<>(counts.entrySet());
            sorted.sort(Map.Entry.<Block, Integer>comparingByValue().reversed());
            JsonArray blocks = new JsonArray();
            boolean truncated = false;
            int listed = 0;
            for (Map.Entry<Block, Integer> entry : sorted) {
                if (listed >= 40) {
                    truncated = true;
                    break;
                }
                Block block = entry.getKey();
                JsonObject blockJson = new JsonObject();
                blockJson.addProperty("id", ids.computeIfAbsent(block,
                        b -> BuiltInRegistries.BLOCK.getKey(b).toString()));
                blockJson.addProperty("name", block.getName().getString());
                blockJson.addProperty("count", entry.getValue());
                blocks.add(blockJson);
                listed++;
            }
            out.add("blocks", blocks);
            if (truncated) {
                out.addProperty("blocksTruncated", true);
            }
            if (!filter.isEmpty()) {
                out.add("matches", matches);
                if (matches.size() >= 50) {
                    out.addProperty("matchesTruncated", true);
                }
            }
            if (includeEntities) {
                AABB box = new AABB(center.getX() - radius, center.getY() - radius, center.getZ() - radius,
                        center.getX() + radius + 1, center.getY() + radius + 1, center.getZ() + radius + 1);
                List<Entity> entities = new ArrayList<>(level.getEntities(player, box, e -> e != player));
                entities.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
                JsonArray entityArray = new JsonArray();
                int count = 0;
                boolean entitiesTruncated = false;
                for (Entity entity : entities) {
                    if (count >= 30) {
                        entitiesTruncated = true;
                        break;
                    }
                    JsonObject e = new JsonObject();
                    ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
                    e.addProperty("entityId", entity.getId());
                    e.addProperty("id", typeId == null ? "unknown" : typeId.toString());
                    e.addProperty("name", entity.getDisplayName().getString());
                    e.addProperty("distance", round(Math.sqrt(entity.distanceToSqr(player)), 1));
                    JsonObject p = new JsonObject();
                    p.addProperty("x", round(entity.getX(), 1));
                    p.addProperty("y", round(entity.getY(), 1));
                    p.addProperty("z", round(entity.getZ(), 1));
                    e.add("pos", p);
                    entityArray.add(e);
                    count++;
                }
                out.add("entities", entityArray);
                if (entitiesTruncated) {
                    out.addProperty("entitiesTruncated", true);
                }
            }
            return out;
        });
    }

    @Override
    public ScreenshotResult screenshot() throws Exception {
        if (gameDir == null) {
            throw new IllegalStateException("Game directory is not available");
        }
        Path screenshotDir = gameDir.resolve("mykei").resolve("screenshots");
        CompletableFuture<ScreenshotResult> future = new CompletableFuture<>();
        KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null || minecraft.player == null) {
                throw new IllegalStateException("Player is not in a world");
            }
            ScreenCaptureService.request(screenshotDir, future);
            return null;
        });
        try {
            return future.get(12, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            ScreenCaptureService.cancel(future);
            throw new IllegalStateException("Screenshot timed out (game window may not be rendering)");
        } catch (InterruptedException e) {
            ScreenCaptureService.cancel(future);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Screenshot cancelled");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception exception) {
                throw exception;
            }
            throw new IllegalStateException(cause == null ? "Screenshot failed" : cause.getMessage());
        }
    }

    private static void addItem(JsonObject out, String key, ItemStack stack) {
        JsonObject item = itemSummary(stack);
        if (item != null) {
            out.add(key, item);
        }
    }

    private static JsonObject itemSummary(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        JsonObject item = new JsonObject();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        item.addProperty("id", id == null ? "unknown" : id.toString());
        item.addProperty("name", stack.getHoverName().getString());
        item.addProperty("count", stack.getCount());
        return item;
    }

    private static double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }
}
