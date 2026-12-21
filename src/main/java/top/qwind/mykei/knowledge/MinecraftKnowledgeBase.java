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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModInfo;
import top.qwind.mykei.MyKeiMod;
import top.qwind.mykei.util.KeiThreads;

public final class MinecraftKnowledgeBase implements KnowledgeBase {
    private record TranslationMaps(Map<String, String> english, Map<String, String> chinese) {
    }

    private record RecipeSnapshot(List<Recipe<?>> recipes, RegistryAccess access) {
    }

    private final Path gameDir;
    private volatile List<ItemEntry> items;
    private volatile RecipeIndex recipeIndex;
    private volatile List<ModEntry> mods;
    private volatile FtbQuestIndex questIndex;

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
        ItemEntry matched = null;
        for (ItemEntry entry : all) {
            if (entry.id().toLowerCase(Locale.ROOT).equals(needle)) {
                matched = entry;
                break;
            }
        }
        if (matched == null) {
            List<ItemEntry> ranked = rankItems(all, idOrName.trim());
            if (ranked.isEmpty()) {
                return Optional.empty();
            }
            matched = ranked.get(0);
        }
        JsonObject out = matched.toJson();
        out.addProperty("modName", modDisplayName(matched.modId()));
        out.add("tooltip", itemTooltip(matched));
        return Optional.of(out);
    }

    private static String modDisplayName(String modId) {
        for (IModInfo info : ModList.get().getMods()) {
            if (modId.equals(info.getModId())) {
                return info.getDisplayName();
            }
        }
        return modId;
    }

    private static int tooltipKeyRank(String key) {
        if (key.endsWith(".summary")) {
            return 0;
        }
        if (key.endsWith(".description")) {
            return 1;
        }
        if (key.contains(".condition")) {
            return 2;
        }
        if (key.contains(".behaviour") || key.contains(".behavior")) {
            return 3;
        }
        return 4;
    }

    private static JsonArray itemTooltip(ItemEntry entry) {
        List<String> lines;
        try {
            lines = KeiThreads.callClient(() -> {
                Minecraft minecraft = Minecraft.getInstance();
                ResourceLocation id = ResourceLocation.tryParse(entry.id());
                if (id == null) {
                    return List.of();
                }
                Item item = BuiltInRegistries.ITEM.get(id);
                if (item == null || item == Items.AIR) {
                    return List.of();
                }
                ItemStack stack = new ItemStack(item);
                List<String> result = new ArrayList<>();
                for (Component component : stack.getTooltipLines(minecraft.player, TooltipFlag.Default.NORMAL)) {
                    String text = component.getString().replaceAll("[ \\t]+", " ").trim();
                    if (!text.isEmpty() && !entry.names().contains(text) && !result.contains(text)) {
                        result.add(text);
                    }
                }
                String prefix = stack.getDescriptionId() + ".tooltip.";
                Map<String, String> lang = net.minecraft.locale.Language.getInstance().getLanguageData();
                List<String> tooltipKeys = new ArrayList<>();
                for (String key : lang.keySet()) {
                    if (key.startsWith(prefix)) {
                        tooltipKeys.add(key);
                    }
                }
                tooltipKeys.sort(Comparator
                        .comparingInt(MinecraftKnowledgeBase::tooltipKeyRank)
                        .thenComparing(key -> key));
                for (String key : tooltipKeys) {
                    if (key.endsWith("holdForDescription") || key.endsWith("keyShift")
                            || key.endsWith("keyCtrl") || key.endsWith("keyAlt")) {
                        continue;
                    }
                    String value = lang.get(key);
                    if (value == null) {
                        continue;
                    }
                    String cleaned = value.replaceAll("_([^_]+)_", "$1")
                            .replaceAll("[ \\t]+", " ").trim();
                    if (!cleaned.isEmpty() && !cleaned.contains("[%1$s]") && !result.contains(cleaned)) {
                        result.add(cleaned);
                    }
                }
                return result;
            });
        } catch (Exception e) {
            lines = List.of();
        }
        JsonArray array = new JsonArray();
        lines.forEach(array::add);
        return array;
    }

    @Override
    public List<JsonObject> recipeLookup(String itemQuery, int limit) throws Exception {
        if (itemQuery == null || itemQuery.isBlank() || limit <= 0) {
            return List.of();
        }
        RecipeIndex index = ensureRecipes();
        String query = itemQuery.trim();
        int clamped = Math.min(50, limit);
        Map<String, RecipeEntry> merged = new LinkedHashMap<>();
        Set<String> ids = resolveItemIds(query);
        boolean exactIdQuery = isExactIdQuery(query, ids);
        if (!exactIdQuery) {
            for (RecipeEntry entry : index.findByOutput(query, clamped)) {
                merged.put(entry.id(), entry);
            }
        }
        if (!ids.isEmpty()) {
            for (RecipeEntry entry : index.all()) {
                if (merged.size() >= clamped) {
                    break;
                }
                if (ids.contains(entry.outputId())) {
                    merged.putIfAbsent(entry.id(), entry);
                }
            }
        }
        return merged.values().stream().limit(clamped).map(RecipeEntry::toJson).toList();
    }

    @Override
    public List<JsonObject> recipeUsage(String itemQuery, int limit) throws Exception {
        if (itemQuery == null || itemQuery.isBlank() || limit <= 0) {
            return List.of();
        }
        RecipeIndex index = ensureRecipes();
        String query = itemQuery.trim();
        int clamped = Math.min(50, limit);
        Map<String, RecipeEntry> merged = new LinkedHashMap<>();
        Set<String> ids = resolveItemIds(query);
        boolean exactIdQuery = isExactIdQuery(query, ids);
        if (!exactIdQuery) {
            for (RecipeEntry entry : index.findByIngredient(query, clamped)) {
                merged.put(entry.id(), entry);
            }
        }
        if (!ids.isEmpty()) {
            for (RecipeEntry entry : index.all()) {
                if (merged.size() >= clamped) {
                    break;
                }
                boolean uses = false;
                for (List<RecipeIngredient> slot : entry.ingredients()) {
                    for (RecipeIngredient ingredient : slot) {
                        if (ids.contains(ingredient.id())) {
                            uses = true;
                            break;
                        }
                    }
                    if (uses) {
                        break;
                    }
                }
                if (uses) {
                    merged.putIfAbsent(entry.id(), entry);
                }
            }
        }
        return merged.values().stream().limit(clamped).map(RecipeEntry::toJson).toList();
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
        FtbQuestIndex index = ensureQuests();
        if (index.chapters().isEmpty()) {
            return legacyQuestSnippets(query.trim(), limit);
        }
        return index.search(query.trim(), Math.min(50, limit));
    }

    @Override
    public List<JsonObject> questChapters(int limit) throws Exception {
        if (limit <= 0 || gameDir == null) {
            return List.of();
        }
        return ensureQuests().chapterSummaries(Math.min(100, limit));
    }

    @Override
    public Optional<JsonObject> questChapter(String query, int limit, int offset) throws Exception {
        if (query == null || query.isBlank() || gameDir == null) {
            return Optional.empty();
        }
        return ensureQuests().chapter(query.trim(), Math.max(0, Math.min(100, limit)), Math.max(0, offset));
    }

    private FtbQuestIndex ensureQuests() {
        FtbQuestIndex local = questIndex;
        if (local != null) {
            return local;
        }
        synchronized (this) {
            if (questIndex != null) {
                return questIndex;
            }
            if (gameDir == null) {
                questIndex = new FtbQuestIndex(List.of());
                return questIndex;
            }
            Path root = gameDir.resolve("config").resolve("ftbquests").resolve("quests");
            Path chapters = root.resolve("chapters");
            if (!Files.isDirectory(chapters)) {
                questIndex = new FtbQuestIndex(List.of());
                return questIndex;
            }
            Map<String, String> groups = Map.of();
            Path groupFile = root.resolve("chapter_groups.snbt");
            if (Files.isRegularFile(groupFile)) {
                try {
                    groups = FtbQuestParser.parseChapterGroups(Files.readString(groupFile, StandardCharsets.UTF_8));
                } catch (Exception e) {
                    MyKeiMod.LOGGER.warn("my-KEI failed to parse FTB quest chapter groups: {}", e.getMessage());
                }
            }
            List<FtbQuestParser.Chapter> parsed = new ArrayList<>();
            try (Stream<Path> files = Files.list(chapters)) {
                List<Path> sorted = files.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().endsWith(".snbt"))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .toList();
                for (Path file : sorted) {
                    try {
                        String fileName = file.getFileName().toString();
                        String fallback = fileName.endsWith(".snbt")
                                ? fileName.substring(0, fileName.length() - 5) : fileName;
                        parsed.add(FtbQuestParser.parseChapter(fallback,
                                Files.readString(file, StandardCharsets.UTF_8), groups));
                    } catch (Exception e) {
                        MyKeiMod.LOGGER.warn("my-KEI failed to parse FTB quest chapter {}: {}",
                                file.getFileName(), e.getMessage());
                    }
                }
            } catch (IOException e) {
                MyKeiMod.LOGGER.warn("my-KEI failed to read FTB quest chapters: {}", e.getMessage());
            }
            questIndex = new FtbQuestIndex(parsed);
            return questIndex;
        }
    }

    private List<JsonObject> legacyQuestSnippets(String query, int limit) throws IOException {
        Path chapters = gameDir.resolve("config").resolve("ftbquests").resolve("quests").resolve("chapters");
        if (!Files.isDirectory(chapters)) {
            return List.of();
        }
        String needle = query.toLowerCase(Locale.ROOT);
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

    private Set<String> resolveItemIds(String query) throws Exception {
        Set<String> ids = new LinkedHashSet<>();
        String normalizedQuery = SearchUtils.normalize(query);
        List<ItemEntry> ranked = rankItems(ensureItems(), query);
        for (ItemEntry entry : ranked) {
            if (SearchUtils.normalize(entry.id()).equals(normalizedQuery)) {
                return Set.of(entry.id());
            }
        }
        for (ItemEntry entry : ranked) {
            ids.add(entry.id());
            if (ids.size() >= 5) {
                break;
            }
        }
        return ids;
    }

    private static boolean isExactIdQuery(String query, Set<String> resolvedIds) {
        if (resolvedIds.size() != 1) {
            return false;
        }
        String id = resolvedIds.iterator().next();
        return SearchUtils.normalize(id).equals(SearchUtils.normalize(query));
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
            TranslationMaps translations;
            try {
                translations = KeiThreads.callClient(() ->
                        new TranslationMaps(ClientTranslations.english(), ClientTranslations.chinese()));
            } catch (Exception e) {
                translations = new TranslationMaps(Map.of(), Map.of());
            }
            items = buildItems(translations);
            return items;
        }
    }

    private static List<ItemEntry> buildItems(TranslationMaps translations) {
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
            String current = stack.getHoverName().getString();
            String descriptionId = stack.getDescriptionId();
            String englishName = translations.english().getOrDefault(descriptionId, current);
            String chineseName = translations.chinese().getOrDefault(descriptionId, current);
            LinkedHashSet<String> names = new LinkedHashSet<>();
            names.add(current);
            if (englishName != null && !englishName.isBlank()) {
                names.add(englishName);
            }
            if (chineseName != null && !chineseName.isBlank()) {
                names.add(chineseName);
            }
            List<String> tags = stack.getTags().map(tag -> tag.location().toString()).sorted().toList();
            list.add(new ItemEntry(id.toString(), current, id.getNamespace(), tags, stack.getMaxStackSize(),
                    List.copyOf(names)));
        }
        return list;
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
            RecipeSnapshot snapshot = KeiThreads.callClient(() -> {
                Minecraft minecraft = Minecraft.getInstance();
                ClientLevel level = minecraft.level;
                if (level == null) {
                    throw new IllegalStateException("Player is not in a world");
                }
                RecipeManager manager = level.getRecipeManager();
                return new RecipeSnapshot(List.copyOf(manager.getRecipes()), level.registryAccess());
            });
            recipeIndex = new RecipeIndex(collectRecipes(snapshot));
            return recipeIndex;
        }
    }

    private static List<RecipeEntry> collectRecipes(RecipeSnapshot snapshot) {
        List<RecipeEntry> entries = new ArrayList<>();
        RegistryAccess access = snapshot.access();
        for (Recipe<?> recipe : snapshot.recipes()) {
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
