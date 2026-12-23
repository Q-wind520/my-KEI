package top.qwind.mykei.tool.knowledge;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import top.qwind.mykei.knowledge.KnowledgeBase;
import top.qwind.mykei.tool.KeiTool;
import top.qwind.mykei.tool.PermissionLevel;
import top.qwind.mykei.tool.ToolResult;

class KnowledgeToolsTest {
    static final class FakeKnowledgeBase implements KnowledgeBase {
        final List<String> calls = new ArrayList<>();
        int lastLimit = -1;
        String lastQuery = "";
        String lastFilter = "";
        int lastOffset = -1;

        private List<JsonObject> one(String key) {
            JsonObject object = new JsonObject();
            object.addProperty(key, lastQuery);
            return List.of(object);
        }

        @Override
        public List<JsonObject> searchItems(String query, int limit) {
            calls.add("searchItems");
            lastQuery = query;
            lastLimit = limit;
            return one("item");
        }

        @Override
        public Optional<JsonObject> itemInfo(String idOrName) {
            calls.add("itemInfo");
            lastQuery = idOrName;
            if ("missing".equals(idOrName)) {
                return Optional.empty();
            }
            JsonObject object = new JsonObject();
            object.addProperty("id", idOrName);
            return Optional.of(object);
        }

        @Override
        public List<JsonObject> recipeLookup(String itemQuery, int limit) {
            calls.add("recipeLookup");
            lastQuery = itemQuery;
            lastLimit = limit;
            return one("lookup");
        }

        @Override
        public List<JsonObject> recipeUsage(String itemQuery, int limit) {
            calls.add("recipeUsage");
            lastQuery = itemQuery;
            lastLimit = limit;
            return one("usage");
        }

        @Override
        public List<JsonObject> craftable(int limit) {
            calls.add("craftable");
            lastLimit = limit;
            return one("craftable");
        }

        @Override
        public List<JsonObject> mods(String query, int limit) {
            calls.add("mods");
            lastQuery = query;
            lastLimit = limit;
            return one("mod");
        }

        @Override
        public List<JsonObject> quests(String query, int limit) {
            calls.add("quests");
            lastQuery = query;
            lastLimit = limit;
            return one("quest");
        }

        @Override
        public List<JsonObject> questChapters(int limit) {
            calls.add("questChapters");
            lastLimit = limit;
            return one("chapter");
        }

        @Override
        public Optional<JsonObject> questChapter(String query, int limit, int offset) {
            calls.add("questChapter");
            lastQuery = query;
            lastLimit = limit;
            if ("missing".equals(query)) {
                return Optional.empty();
            }
            JsonObject object = new JsonObject();
            object.addProperty("chapter", query);
            object.addProperty("offset", offset);
            return Optional.of(object);
        }

        @Override
        public Optional<JsonObject> questProgress(String chapter, String filter, int limit, int offset) {
            calls.add("questProgress");
            lastQuery = chapter;
            lastFilter = filter;
            lastLimit = limit;
            lastOffset = offset;
            if ("missing".equals(chapter)) {
                return Optional.empty();
            }
            JsonObject object = new JsonObject();
            object.addProperty("provider", "fake");
            object.addProperty("progressAvailable", true);
            object.addProperty("chapter", chapter);
            object.addProperty("filter", filter);
            object.addProperty("limit", limit);
            object.addProperty("offset", offset);
            return Optional.of(object);
        }
    }

    private static JsonObject args(String... keyValues) {
        JsonObject args = new JsonObject();
        for (int i = 0; i < keyValues.length; i += 2) {
            args.addProperty(keyValues[i], keyValues[i + 1]);
        }
        return args;
    }

    private static JsonObject argsWithInt(String query, int limit) {
        JsonObject args = new JsonObject();
        if (query != null) {
            args.addProperty("query", query);
        }
        args.addProperty("limit", limit);
        return args;
    }

    private static void assertBasicTool(KeiTool tool, String name) {
        assertEquals(name, tool.name());
        assertEquals(PermissionLevel.OBSERVE, tool.permission());
        assertFalse(tool.requiresConfirmation());
        assertFalse(tool.description().isBlank());
        assertEquals("object", tool.inputSchema().get("type").getAsString());
    }

    private static String dataString(ToolResult result) {
        return result.data().toString();
    }

    @Test
    void knowledgeToolsDelegateAndClampLimits() throws Exception {
        FakeKnowledgeBase kb = new FakeKnowledgeBase();
        ItemsSearchTool search = new ItemsSearchTool(kb);
        assertBasicTool(search, "items.search");
        ToolResult r = search.execute(argsWithInt("iron", 999));
        assertTrue(r.ok(), r.error());
        assertEquals(50, kb.lastLimit);
        assertEquals("iron", kb.lastQuery);
        assertTrue(dataString(r).contains("\"item\":\"iron\""));
        assertTrue(search.inputSchema().getAsJsonObject("properties").getAsJsonObject("query").get("type").getAsString().equals("string"));
        assertFalse(search.execute(new JsonObject()).ok());

        ItemsInfoTool info = new ItemsInfoTool(kb);
        assertBasicTool(info, "items.info");
        ToolResult found = info.execute(args("query", "minecraft:iron_ingot"));
        assertTrue(found.ok());
        assertTrue(dataString(found).contains("minecraft:iron_ingot"));
        assertFalse(info.execute(args("query", "missing")).ok());

        RecipesLookupTool lookup = new RecipesLookupTool(kb);
        assertBasicTool(lookup, "recipes.lookup");
        ToolResult lookupResult = lookup.execute(argsWithInt("iron ingot", 0));
        assertTrue(lookupResult.ok());
        assertEquals(1, kb.lastLimit);
        assertTrue(dataString(lookupResult).contains("lookup"));

        RecipesUsageTool usage = new RecipesUsageTool(kb);
        assertBasicTool(usage, "recipes.usage");
        ToolResult usageResult = usage.execute(argsWithInt("stick", 7));
        assertTrue(usageResult.ok());
        assertEquals(7, kb.lastLimit);
        assertTrue(dataString(usageResult).contains("usage"));

        RecipesCraftableTool craftable = new RecipesCraftableTool(kb);
        assertBasicTool(craftable, "recipes.craftable");
        ToolResult craftableResult = craftable.execute(argsWithInt(null, 5));
        assertTrue(craftableResult.ok());
        assertEquals(5, kb.lastLimit);
        assertTrue(dataString(craftableResult).contains("craftable"));

        ModsListTool mods = new ModsListTool(kb);
        assertBasicTool(mods, "mods.list");
        ToolResult modsResult = mods.execute(new JsonObject());
        assertTrue(modsResult.ok());
        assertEquals("", kb.lastQuery);
        assertEquals(20, kb.lastLimit);
        assertTrue(dataString(modsResult).contains("mod"));

        QuestsSearchTool quests = new QuestsSearchTool(kb);
        assertBasicTool(quests, "quests.search");
        ToolResult questsResult = quests.execute(args("query", "steel"));
        assertTrue(questsResult.ok());
        assertEquals("steel", kb.lastQuery);
        assertEquals(5, kb.lastLimit);
        assertTrue(dataString(questsResult).contains("quest"));
        assertFalse(quests.execute(new JsonObject()).ok());

        QuestChaptersTool chapters = new QuestChaptersTool(kb);
        assertBasicTool(chapters, "quests.chapters");
        ToolResult chaptersResult = chapters.execute(new JsonObject());
        assertTrue(chaptersResult.ok());
        assertEquals(30, kb.lastLimit);
        assertTrue(dataString(chaptersResult).contains("chapter"));

        QuestChapterTool chapter = new QuestChapterTool(kb);
        assertBasicTool(chapter, "quests.chapter");
        JsonObject chapterArgs = args("query", "genesis");
        chapterArgs.addProperty("limit", 12);
        chapterArgs.addProperty("offset", 4);
        ToolResult chapterResult = chapter.execute(chapterArgs);
        assertTrue(chapterResult.ok());
        assertEquals("genesis", kb.lastQuery);
        assertEquals(12, kb.lastLimit);
        assertTrue(dataString(chapterResult).contains("\"offset\":4"));
        assertFalse(chapter.execute(args("query", "missing")).ok());
        assertFalse(chapter.execute(new JsonObject()).ok());

        QuestProgressTool progress = new QuestProgressTool(kb);
        assertBasicTool(progress, "quests.progress");
        JsonObject progressArgs = args("chapter", "genesis", "filter", "completed");
        progressArgs.addProperty("limit", 999);
        progressArgs.addProperty("offset", -3);
        ToolResult progressResult = progress.execute(progressArgs);
        assertTrue(progressResult.ok(), progressResult.error());
        assertEquals("questProgress", kb.calls.get(kb.calls.size() - 1));
        assertEquals("genesis", kb.lastQuery);
        assertEquals("completed", kb.lastFilter);
        assertEquals(100, kb.lastLimit);
        assertEquals(0, kb.lastOffset);
        assertTrue(dataString(progressResult).contains("\"provider\":\"fake\""));
        assertTrue(progress.inputSchema().getAsJsonObject("properties").getAsJsonObject("filter")
                .getAsJsonArray("enum").size() >= 4);
        assertFalse(progress.execute(args("filter", "bogus")).ok());
        assertFalse(progress.execute(args("chapter", "missing")).ok());
    }

    @Test
    void logAndConfigToolsRedactAndJailPaths(@TempDir Path dir) throws Exception {
        Path logs = dir.resolve("logs");
        Files.createDirectories(logs);
        Path log = logs.resolve("latest.log");
        Files.writeString(log, "line1\nline2 sk-secret-token\nline3\n");

        LogsTailTool tail = new LogsTailTool(log, "sk-secret-token");
        assertBasicTool(tail, "logs.tail");
        JsonObject tailArgs = new JsonObject();
        tailArgs.addProperty("lines", 2);
        ToolResult tailResult = tail.execute(tailArgs);
        assertTrue(tailResult.ok(), tailResult.error());
        assertFalse(dataString(tailResult).contains("sk-secret-token"));
        assertTrue(dataString(tailResult).contains("line3"));
        assertTrue(dataString(tailResult).contains("***"));
        assertFalse(new LogsTailTool(dir.resolve("missing.log")).execute(new JsonObject()).ok());

        LogsSearchTool search = new LogsSearchTool(log, "sk-secret-token");
        assertBasicTool(search, "logs.search");
        ToolResult searchResult = search.execute(args("query", "secret"));
        assertTrue(searchResult.ok(), searchResult.error());
        assertTrue(dataString(searchResult).contains("line2"));
        assertFalse(dataString(searchResult).contains("sk-secret-token"));

        Path config = dir.resolve("config");
        Files.createDirectories(config);
        Files.writeString(config.resolve("sample.toml"), "apiUrl = \"https://example\"\napiKey = \"sk-secret-token\"\n");
        Files.writeString(dir.resolve("outside.toml"), "apiKey = \"sk-secret-token\"\n");
        ConfigReadTool configTool = new ConfigReadTool(config, "sk-secret-token");
        assertBasicTool(configTool, "config.read");
        ToolResult listResult = configTool.execute(new JsonObject());
        assertTrue(listResult.ok(), listResult.error());
        assertEquals("sample.toml", listResult.data().getAsJsonObject().getAsJsonArray("files").get(0).getAsString());
        ToolResult readResult = configTool.execute(args("path", "sample.toml"));
        assertTrue(readResult.ok(), readResult.error());
        String content = readResult.data().getAsJsonObject().get("content").getAsString();
        assertFalse(content.contains("sk-secret-token"));
        assertTrue(content.contains("apiKey = \"***\""));
        ToolResult jail = configTool.execute(args("path", "../outside.toml"));
        assertFalse(jail.ok());
        assertFalse(configTool.execute(args("path", "missing.toml")).ok());
    }
}
