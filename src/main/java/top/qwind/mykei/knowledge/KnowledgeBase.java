package top.qwind.mykei.knowledge;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Optional;

public interface KnowledgeBase {
    List<JsonObject> searchItems(String query, int limit) throws Exception;

    Optional<JsonObject> itemInfo(String idOrName) throws Exception;

    List<JsonObject> recipeLookup(String itemQuery, int limit) throws Exception;

    List<JsonObject> recipeUsage(String itemQuery, int limit) throws Exception;

    List<JsonObject> craftable(int limit) throws Exception;

    List<JsonObject> mods(String query, int limit) throws Exception;

    List<JsonObject> quests(String query, int limit) throws Exception;

    List<JsonObject> questChapters(int limit) throws Exception;

    Optional<JsonObject> questChapter(String query, int limit, int offset) throws Exception;

    default QuestProgressRegistry questProgressRegistry() {
        return QuestProgressRegistry.empty();
    }

    default Optional<JsonObject> questProgress(String chapter, String filter, int limit, int offset) throws Exception {
        return Optional.empty();
    }
}
