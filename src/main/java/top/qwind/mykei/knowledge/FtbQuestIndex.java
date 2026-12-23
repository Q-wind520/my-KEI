package top.qwind.mykei.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class FtbQuestIndex {
    private static final int DESCRIPTION_LIMIT = 900;
    private static final int CHAPTER_DESCRIPTION_LIMIT = 450;

    private final List<FtbQuestParser.Chapter> chapters;
    private final Map<String, String> questTitles = new LinkedHashMap<>();

    public FtbQuestIndex(List<FtbQuestParser.Chapter> chapters) {
        this.chapters = chapters == null ? List.of() : List.copyOf(chapters);
        for (FtbQuestParser.Chapter chapter : this.chapters) {
            for (FtbQuestParser.Quest quest : chapter.quests()) {
                if (!quest.id().isBlank()) {
                    questTitles.putIfAbsent(quest.id(), quest.title());
                }
            }
        }
    }

    public List<FtbQuestParser.Chapter> chapters() {
        return chapters;
    }

    public List<JsonObject> search(String query, int limit) {
        if (query == null || query.isBlank() || limit <= 0) {
            return List.of();
        }
        record Match(FtbQuestParser.Chapter chapter, FtbQuestParser.Quest quest, int score) {
        }
        List<Match> matches = new ArrayList<>();
        for (FtbQuestParser.Chapter chapter : chapters) {
            int chapterScore = SearchUtils.score(query, chapter.filename(), chapter.title(), chapter.groupTitle());
            for (FtbQuestParser.Quest quest : chapter.quests()) {
                int score = quest.score(query) + chapterScore;
                if (score > 0) {
                    matches.add(new Match(chapter, quest, score));
                }
            }
        }
        matches.sort(Comparator.comparingInt(Match::score).reversed()
                .thenComparingInt(m -> m.chapter().orderIndex())
                .thenComparing(m -> m.quest().id()));
        List<JsonObject> results = new ArrayList<>();
        for (Match match : matches) {
            if (results.size() >= limit) {
                break;
            }
            results.add(questJson(match.chapter(), match.quest()));
        }
        return results;
    }

    public List<JsonObject> chapterSummaries(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        List<FtbQuestParser.Chapter> sorted = new ArrayList<>(chapters);
        sorted.sort(Comparator.comparing(FtbQuestParser.Chapter::groupTitle)
                .thenComparingInt(FtbQuestParser.Chapter::orderIndex)
                .thenComparing(FtbQuestParser.Chapter::filename));
        List<JsonObject> results = new ArrayList<>();
        for (FtbQuestParser.Chapter chapter : sorted) {
            if (results.size() >= limit) {
                break;
            }
            JsonObject object = new JsonObject();
            object.addProperty("file", chapter.filename());
            object.addProperty("title", chapter.title());
            object.addProperty("group", chapter.groupTitle());
            object.addProperty("orderIndex", chapter.orderIndex());
            object.addProperty("questCount", chapter.quests().size());
            results.add(object);
        }
        return results;
    }

    public Optional<JsonObject> chapter(String query) {
        return chapter(query, 100, 0);
    }

    public Optional<FtbQuestParser.Chapter> findChapter(String query) {
        if (query == null || query.isBlank()) {
            return Optional.empty();
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        FtbQuestParser.Chapter found = null;
        for (FtbQuestParser.Chapter chapter : chapters) {
            if (chapter.filename().equalsIgnoreCase(needle)
                    || chapter.id().equalsIgnoreCase(needle)) {
                found = chapter;
                break;
            }
            if (chapter.filename().toLowerCase(Locale.ROOT).contains(needle)
                    || chapter.title().toLowerCase(Locale.ROOT).contains(needle)
                    || chapter.groupTitle().toLowerCase(Locale.ROOT).contains(needle)) {
                if (found == null) {
                    found = chapter;
                }
            }
        }
        return Optional.ofNullable(found);
    }

    public Optional<FtbQuestParser.Chapter> chapterByFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return Optional.empty();
        }
        for (FtbQuestParser.Chapter chapter : chapters) {
            if (chapter.filename().equalsIgnoreCase(filename)) {
                return Optional.of(chapter);
            }
        }
        return Optional.empty();
    }

    public Optional<JsonObject> chapter(String query, int limit, int offset) {
        Optional<FtbQuestParser.Chapter> foundChapter = findChapter(query);
        if (foundChapter.isEmpty()) {
            return Optional.empty();
        }
        FtbQuestParser.Chapter found = foundChapter.get();
        int start = Math.max(0, offset);
        int pageSize = Math.max(0, limit);
        JsonObject object = new JsonObject();
        object.addProperty("file", found.filename());
        object.addProperty("title", found.title());
        object.addProperty("group", found.groupTitle());
        object.addProperty("orderIndex", found.orderIndex());
        object.addProperty("questCount", found.quests().size());
        object.addProperty("offset", start);
        JsonArray quests = new JsonArray();
        for (int i = start; i < found.quests().size() && quests.size() < pageSize; i++) {
            FtbQuestParser.Quest quest = found.quests().get(i);
            JsonObject q = questJson(found, quest, CHAPTER_DESCRIPTION_LIMIT);
            q.remove("chapter");
            q.remove("chapterTitle");
            q.remove("group");
            q.remove("orderIndex");
            quests.add(q);
        }
        object.addProperty("returned", quests.size());
        object.add("quests", quests);
        if (start + quests.size() < found.quests().size()) {
            object.addProperty("hasMore", true);
            object.addProperty("nextOffset", start + quests.size());
        }
        return Optional.of(object);
    }

    public JsonObject questJson(FtbQuestParser.Chapter chapter, FtbQuestParser.Quest quest) {
        return questJson(chapter, quest, DESCRIPTION_LIMIT);
    }

    private JsonObject questJson(FtbQuestParser.Chapter chapter, FtbQuestParser.Quest quest, int descriptionLimit) {
        JsonObject object = new JsonObject();
        object.addProperty("chapter", chapter.filename());
        object.addProperty("chapterTitle", chapter.title());
        object.addProperty("group", chapter.groupTitle());
        object.addProperty("orderIndex", chapter.orderIndex());
        object.addProperty("id", quest.id());
        object.addProperty("title", displayTitle(quest));
        if (!quest.subtitle().isBlank()) {
            object.addProperty("subtitle", quest.subtitle());
        }
        String description = quest.description();
        if (description.length() > descriptionLimit) {
            description = description.substring(0, descriptionLimit) + "...";
        }
        object.addProperty("description", description);
        JsonArray tasks = new JsonArray();
        quest.tasks().forEach(tasks::add);
        object.add("tasks", tasks);
        JsonArray rewards = new JsonArray();
        quest.rewards().forEach(rewards::add);
        object.add("rewards", rewards);
        JsonArray dependencies = new JsonArray();
        for (String dependency : quest.dependencies()) {
            dependencies.add(questTitles.getOrDefault(dependency, dependency));
        }
        object.add("dependencies", dependencies);
        if (!quest.icon().isBlank()) {
            object.addProperty("icon", quest.icon());
        }
        return object;
    }

    public static String displayTitle(FtbQuestParser.Quest quest) {
        if (!quest.title().isBlank()) {
            return quest.title();
        }
        if (!quest.subtitle().isBlank()) {
            return quest.subtitle();
        }
        String description = quest.description();
        if (description.isBlank()) {
            return quest.id();
        }
        int newline = description.indexOf('\n');
        String firstLine = newline > 0 ? description.substring(0, newline) : description;
        return firstLine.length() > 60 ? firstLine.substring(0, 60) + "..." : firstLine;
    }
}
