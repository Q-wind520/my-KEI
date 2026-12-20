package top.qwind.mykei.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModInfo;
import top.qwind.mykei.util.KeiThreads;

public final class MinecraftKnowledgeBase implements KnowledgeBase {
    private final Path gameDir;
    private volatile List<ItemEntry> items;
    private volatile RecipeIndex recipeIndex;
    private volatile List<ModEntry> mods;

    public MinecraftKnowledgeBase(Path gameDir) {
        this.gameDir = gameDir;
    }

    @Override
    public List<JsonObject> searchItems(String query, int limit) throws Exception {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        int clamped = Math.max(1, Math.min(50, limit));
        List<ItemEntry> all = ensureItems();
        return rankItems(all, query.trim()).stream().limit(clamped).map(ItemEntry::toJson).toList();
    }

    @Override
    public Optional<JsonObject> itemInfo(String idOrName) throws Exception {
        if (idOrName == null || idOrName.isBlank()) {
            return Optional.empty();
        }
        List<ItemEntry> all = ensureItems();
        String needle = idOrName.trim().toLowerCase(Locale.ROOT);
        for (ItemEntry entry : all) {
            if (entry.id().toLowerCase(Locale.ROOT).equals(needle)) {
                return Optional.of(entry.toJson());
            }
        }
        List<ItemEntry> ranked = rankItems(all, idOrName.trim());
        return ranked.isEmpty() ? Optional.empty() : Optional.of(ranked.get(0).toJson());
    }

    @Override
    public List<JsonObject> recipeLookup(String itemQuery, int limit) throws Exception {
        if (itemQuery == null || itemQuery.isBlank() || limit <= 0) {
            return List.of();
        }
        RecipeIndex index = ensureRecipes();
        return index.findByOutput(itemQuery.trim(), Math.min(50, limit)).stream().map(RecipeEntry::toJson).toList();
    }

    @Override
    public List<JsonObject> recipeUsage(String itemQuery, int limit) throws Exception {
        if (itemQuery == null || itemQuery.isBlank() || limit <= 0) {
            return List.of();
        }
        RecipeIndex index = ensureRecipes();
        return index.findByIngredient(itemQuery.trim(), Math.min(50, limit)).stream().map(RecipeEntry::toJson).toList();
    }

    @Override
    public List<JsonObject> craftable(int limit) throws Exception {
        if (limit <= 0) {
            return List.of();
        }
        RecipeIndex index = ensureRecipes();
        Map<String, Integer> counts = KeiThreads.callClient(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            if (player == null) {
                throw new IllegalStateException("Player is not in a world");
            }
            Map<String, Integer> map = new HashMap<>();
            for (ItemStack stack : player.getInventory().items) {
                countItem(map, stack);
            }
            for (ItemStack stack : player.getArmorSlots()) {
                countItem(map, stack);
            }
            countItem(map, player.getOffhandItem());
            return map;
        });
        return index.findCraftable(counts, Math.min(50, limit)).stream().map(RecipeEntry::toJson).toList();
    }

    @Override
    public List<JsonObject> mods(String query, int limit) throws Exception {
        String normalizedQuery = query == null ? "" : query.trim();
        List<ModEntry> all = ensureMods();
        int clamped = Math.max(1, Math.min(100, limit));
        List<ModEntry> matched;
        if (normalizedQuery.isEmpty()) {
            matched = all;
        } else {
            matched = all.stream()
                    .filter(mod -> mod.score(normalizedQuery) > 0)
                    .sorted(Comparator.comparingInt((ModEntry mod) -> mod.score(normalizedQuery)).reversed()
                            .thenComparing(ModEntry::id))
                    .toList();
        }
        return matched.stream().limit(clamped).map(ModEntry::toJson).toList();
    }

    @Override
    public List<JsonObject> quests(String query, int limit) throws Exception {
        if (query == null || query.isBlank() || limit <= 0 || gameDir == null) {
            return List.of();
        }
        Path chapters = gameDir.resolve("config").resolve("ftbquests").resolve("quests").resolve("chapters");
        if (!Files.isDirectory(chapters)) {
            return List.of();
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        List<JsonObject> results = new ArrayList<>();
        try (Stream<Path> files = Files.list(chapters)) {
            List<Path> sorted = files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".snbt"))
                    .sorted()
                    .toList();
            for (Path file : sorted) {
                if (results.size() >= limit) {
                    break;
                }
                String snippet = findQuestSnippet(file, needle);
                if (snippet != null) {
                    JsonObject out = new JsonObject();
                    out.addProperty("file", file.getFileName().toString());
                    out.addProperty("snippet", snippet);
                    results.add(out);
                }
            }
        } catch (IOException ignored) {
            return results;
        }
        return results;
    }

    private static String findQuestSnippet(Path file, String needle) throws IOException {
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            return lines.map(String::trim)
                    .filter(line -> line.toLowerCase(Locale.ROOT).contains(needle))
                    .map(line -> line.length() > 240 ? line.substring(0, 240) : line)
                    .findFirst()
                    .orElse(null);
        }
    }

    private static void countItem(Map<String, Integer> counts, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null) {
            counts.merge(id.toString(), stack.getCount(), Integer::sum);
        }
    }

    private static List<ItemEntry> rankItems(List<ItemEntry> all, String query) {
        return all.stream()
                .filter(entry -> entry.score(query) > 0)
                .sorted(Comparator.comparingInt((ItemEntry entry) -> entry.score(query)).reversed()
                        .thenComparing(ItemEntry::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ItemEntry::id))
                .toList();
    }

    private List<ItemEntry> ensureItems() throws Exception {
        List<ItemEntry> local = items;
        if (local != null) {
            return local;
        }
        synchronized (this) {
            if (items != null) {
                return items;
            }
            List<ItemEntry> built = KeiThreads.callClient(() -> {
                List<ItemEntry> list = new ArrayList<>();
                for (Item item : BuiltInRegistries.ITEM) {
                    if (item == Items.AIR) {
                        continue;
                    }
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                    if (id == null) {
                        continue;
                    }
                    ItemStack stack = new ItemStack(item);
                    List<String> tags = stack.getTags().map(tag -> tag.location().toString()).sorted().toList();
                    list.add(new ItemEntry(id.toString(), stack.getHoverName().getString(), id.getNamespace(), tags,
                            stack.getMaxStackSize()));
                }
                return list;
            });
            items = built;
            return built;
        }
    }

    private RecipeIndex ensureRecipes() throws Exception {
        RecipeIndex local = recipeIndex;
        if (local != null) {
            return local;
        }
        synchronized (this) {
            if (recipeIndex != null) {
                return recipeIndex;
            }
            List<RecipeEntry> entries = KeiThreads.callClient(MinecraftKnowledgeBase::collectRecipes);
            recipeIndex = new RecipeIndex(entries);
            return recipeIndex;
        }
    }

    private static List<RecipeEntry> collectRecipes() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            throw new IllegalStateException("Player is not in a world");
        }
        RecipeManager manager = level.getRecipeManager();
        RegistryAccess access = level.registryAccess();
        List<RecipeEntry> entries = new ArrayList<>();
        for (Recipe<?> recipe : manager.getRecipes()) {
            ItemStack result;
            try {
                result = recipe.getResultItem(access);
            } catch (RuntimeException e) {
                continue;
            }
            if (result == null || result.isEmpty()) {
                continue;
            }
            ResourceLocation outputId = BuiltInRegistries.ITEM.getKey(result.getItem());
            String type = recipe.getType().toString();
            try {
                ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                if (typeId != null) {
                    type = typeId.toString();
                }
            } catch (RuntimeException ignored) {
            }
            List<List<RecipeIngredient>> slots = new ArrayList<>();
            try {
                for (Ingredient ingredient : recipe.getIngredients()) {
                    if (ingredient == null || ingredient.isEmpty()) {
                        continue;
                    }
                    Map<String, RecipeIngredient> alternatives = new LinkedHashMap<>();
                    for (ItemStack stack : ingredient.getItems()) {
                        if (stack == null || stack.isEmpty()) {
                            continue;
                        }
                        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                        String itemId = id == null ? "unknown" : id.toString();
                        alternatives.putIfAbsent(itemId,
                                new RecipeIngredient(itemId, stack.getHoverName().getString(), 1));
                    }
                    if (!alternatives.isEmpty()) {
                        slots.add(new ArrayList<>(alternatives.values()));
                    }
                }
            } catch (RuntimeException ignored) {
            }
            ResourceLocation recipeId = recipe.getId();
            entries.add(new RecipeEntry(recipeId == null ? "unknown" : recipeId.toString(), type,
                    outputId == null ? "unknown" : outputId.toString(), result.getHoverName().getString(),
                    result.getCount(), slots));
        }
        return entries;
    }

    private List<ModEntry> ensureMods() {
        List<ModEntry> local = mods;
        if (local != null) {
            return local;
        }
        synchronized (this) {
            if (mods != null) {
                return mods;
            }
            List<ModEntry> built = new ArrayList<>();
            for (IModInfo info : ModList.get().getMods()) {
                String description = info.getDescription() == null ? "" : info.getDescription();
                built.add(new ModEntry(info.getModId(), info.getDisplayName(),
                        String.valueOf(info.getVersion()), description));
            }
            mods = built;
            return built;
        }
    }
}
