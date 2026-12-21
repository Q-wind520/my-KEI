package top.qwind.mykei.knowledge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FtbQuestParser {
    public record Quest(String id, String title, String subtitle, String description, List<String> tasks,
                        List<String> rewards, List<String> dependencies, String icon) {
        public int score(String query) {
            return SearchUtils.score(query, title, subtitle, description,
                    String.join(" ", tasks), String.join(" ", rewards));
        }
    }

    public record Chapter(String filename, String id, String group, String groupTitle, String title,
                          int orderIndex, List<Quest> quests) {
    }

    private FtbQuestParser() {
    }

    @SuppressWarnings("unchecked")
    public static Map<String, String> parseChapterGroups(String snbt) {
        Map<String, String> groups = new LinkedHashMap<>();
        try {
            Object root = SnbtParser.parse(snbt);
            if (!(root instanceof Map<?, ?> rootMap)) {
                return groups;
            }
            Object rawGroups = rootMap.get("chapter_groups");
            if (rawGroups instanceof List<?> list) {
                for (Object entry : list) {
                    if (entry instanceof Map<?, ?> groupMap) {
                        String id = valueString(groupMap.get("id"));
                        String title = cleanText(valueString(groupMap.get("title")));
                        if (!id.isBlank()) {
                            groups.put(id, title);
                        }
                    }
                }
            }
        } catch (RuntimeException ignored) {
        }
        return groups;
    }

    @SuppressWarnings("unchecked")
    public static Chapter parseChapter(String fallbackFilename, String snbt, Map<String, String> groupTitles) {
        Object root = SnbtParser.parse(snbt);
        if (!(root instanceof Map<?, ?> rootMap)) {
            throw new IllegalArgumentException("Chapter root is not a compound");
        }
        String filename = valueString(rootMap.get("filename"));
        if (filename.isBlank()) {
            filename = fallbackFilename == null ? "" : fallbackFilename;
        }
        String id = valueString(rootMap.get("id"));
        String group = valueString(rootMap.get("group"));
        String groupTitle = group.isBlank() ? "" : groupTitles.getOrDefault(group, group);
        String title = cleanText(valueString(rootMap.get("title")));
        if (title.isBlank()) {
            title = filename;
        }
        int orderIndex = numberInt(rootMap.get("order_index"), 0);
        List<Quest> quests = new ArrayList<>();
        Object rawQuests = rootMap.get("quests");
        if (rawQuests instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> questMap) {
                    try {
                        quests.add(parseQuest(questMap));
                    } catch (RuntimeException ignored) {
                    }
                }
            }
        }
        return new Chapter(filename, id, group, groupTitle, title, orderIndex, List.copyOf(quests));
    }

    private static Quest parseQuest(Map<?, ?> map) {
        String id = valueString(map.get("id"));
        String title = cleanText(valueString(map.get("title")));
        String subtitle = cleanText(valueString(map.get("subtitle")));
        String description = parseDescription(map.get("description"));
        List<String> tasks = parseTasks(map.get("tasks"));
        List<String> rewards = parseRewards(map.get("rewards"));
        List<String> dependencies = new ArrayList<>();
        Object rawDependencies = map.get("dependencies");
        if (rawDependencies instanceof List<?> list) {
            for (Object dependency : list) {
                String dep = valueString(dependency);
                if (!dep.isBlank()) {
                    dependencies.add(dep);
                }
            }
        }
        String icon = iconString(map.get("icon"));
        return new Quest(id, title, subtitle, description, List.copyOf(tasks), List.copyOf(rewards),
                List.copyOf(dependencies), icon);
    }

    private static String iconString(Object value) {
        if (value instanceof Map<?, ?> map) {
            return valueString(map.get("id"));
        }
        return valueString(value);
    }

    private static String parseDescription(Object value) {
        if (value == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object element : list) {
                parts.add(cleanText(valueString(element)));
            }
        } else {
            parts.add(cleanText(valueString(value)));
        }
        String joined = String.join("\n", parts);
        joined = joined.replaceAll("\\n{3,}", "\n\n");
        return joined.trim();
    }

    private static List<String> parseTasks(Object value) {
        List<String> result = new ArrayList<>();
        if (!(value instanceof List<?> list)) {
            return result;
        }
        for (Object rawTask : list) {
            if (!(rawTask instanceof Map<?, ?> task)) {
                if (rawTask != null) {
                    result.add(cleanText(valueString(rawTask)));
                }
                continue;
            }
            String type = valueString(task.get("type"));
            String title = cleanText(valueString(task.get("title")));
            List<String> items = new ArrayList<>();
            collectItemIds(task.get("item"), items);
            collectItemIds(task.get("fluid"), items);
            StringBuilder summary = new StringBuilder();
            if (!title.isBlank()) {
                summary.append(title);
            }
            if (!items.isEmpty()) {
                if (summary.length() > 0) {
                    summary.append(" — ");
                }
                summary.append(String.join(" / ", items));
            }
            if (summary.length() == 0) {
                String dimension = valueString(task.get("dimension"));
                String observe = valueString(task.get("to_observe"));
                String stage = valueString(task.get("gamestage"));
                String stat = valueString(task.get("stat"));
                if ("checkmark".equals(type)) {
                    summary.append("Checkmark");
                } else if (!dimension.isBlank()) {
                    summary.append("Dimension: ").append(cleanText(dimension));
                } else if (!observe.isBlank()) {
                    summary.append("Observe: ").append(cleanText(observe));
                } else if (!stage.isBlank()) {
                    summary.append("Game stage: ").append(cleanText(stage));
                } else if (!stat.isBlank()) {
                    summary.append("Stat: ").append(cleanText(stat));
                    Object valueField = task.get("value");
                    if (valueField instanceof Number number) {
                        summary.append(" >= ").append(number.longValue());
                    }
                } else if (task.get("xp_levels") instanceof Number levels) {
                    summary.append("XP levels: ").append(levels.longValue());
                } else if (task.get("command") != null) {
                    summary.append("Command: ").append(cleanText(valueString(task.get("command"))));
                } else if (!type.isBlank()) {
                    summary.append(type);
                } else {
                    summary.append("task");
                }
            } else if (!"item".equals(type) && !"fluid".equals(type) && !"checkmark".equals(type)
                    && task.get("command") != null) {
                summary.append(" [command]");
            }
            result.add(summary.toString().trim());
        }
        return result;
    }

    private static List<String> parseRewards(Object value) {
        List<String> result = new ArrayList<>();
        if (!(value instanceof List<?> list)) {
            return result;
        }
        for (Object rawReward : list) {
            if (!(rawReward instanceof Map<?, ?> reward)) {
                continue;
            }
            List<String> ids = new ArrayList<>();
            collectItemIds(reward.get("item"), ids);
            if (!ids.isEmpty()) {
                result.add("Item: " + String.join(" / ", ids));
                continue;
            }
            if (reward.get("xp") instanceof Number xp) {
                result.add("XP: " + xp.longValue());
                continue;
            }
            String table = valueString(reward.get("loot_table"));
            if (table.isBlank()) {
                table = valueString(reward.get("table_id"));
            }
            if (!table.isBlank()) {
                result.add("Loot table: " + cleanText(table));
                continue;
            }
            String command = valueString(reward.get("command"));
            if (!command.isBlank()) {
                result.add("Command: " + cleanText(command));
                continue;
            }
            String title = cleanText(valueString(reward.get("title")));
            if (!title.isBlank()) {
                result.add(title);
            }
        }
        return result;
    }

    private static void collectItemIds(Object value, List<String> out) {
        if (value == null) {
            return;
        }
        if (value instanceof String text) {
            String clean = cleanText(text);
            if (!clean.isBlank() && !clean.startsWith("itemfilters:")) {
                addUnique(out, clean);
            }
            return;
        }
        if (value instanceof Map<?, ?> map) {
            String rawId = valueString(map.get("id"));
            if (rawId.startsWith("itemfilters:")) {
                Object tag = map.get("tag");
                if (tag instanceof Map<?, ?> tagMap) {
                    if ("itemfilters:tag".equals(rawId)) {
                        String tagValue = valueString(tagMap.get("value"));
                        if (!tagValue.isBlank()) {
                            addUnique(out, "#" + cleanText(tagValue));
                        }
                    } else {
                        collectItemIds(tagMap.get("items"), out);
                    }
                }
                return;
            }
            if (!rawId.isBlank()) {
                addUnique(out, cleanText(rawId));
            }
            String fluidName = valueString(map.get("FluidName"));
            if (!fluidName.isBlank()) {
                addUnique(out, cleanText(fluidName));
            }
            for (Object key : List.of("items", "item", "fluid")) {
                if (map.containsKey(key)) {
                    collectItemIds(map.get(key), out);
                }
            }
            return;
        }
        if (value instanceof List<?> list) {
            for (Object entry : list) {
                collectItemIds(entry, out);
            }
        }
    }

    private static void addUnique(List<String> list, String value) {
        if (value != null && !value.isBlank() && !list.contains(value)) {
            list.add(value);
        }
    }

    public static String cleanText(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String text = raw;
        String trimmed = text.trim();
        if ((trimmed.startsWith("[") || trimmed.startsWith("{"))
                && (trimmed.startsWith("[") || trimmed.contains("\"text\""))) {
            try {
                JsonElement element = JsonParser.parseString(trimmed);
                String extracted = extractJsonText(element);
                if (extracted != null && !extracted.isBlank()) {
                    text = extracted;
                }
            } catch (RuntimeException ignored) {
            }
        }
        text = text.replace("{@pagebreak}", "\n");
        text = text.replaceAll("(?i)\\\\&(?![0-9a-fk-or])", "&");
        text = text.replaceAll("(?i)[&§][0-9a-fk-or]", "");
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        List<String> normalizedLines = new ArrayList<>(lines.length);
        for (String line : lines) {
            normalizedLines.add(line.replaceAll("[ \\t]+", " ").trim());
        }
        int start = 0;
        int end = normalizedLines.size();
        while (start < end && normalizedLines.get(start).isEmpty()) {
            start++;
        }
        while (end > start && normalizedLines.get(end - 1).isEmpty()) {
            end--;
        }
        StringBuilder out = new StringBuilder();
        boolean previousBlank = false;
        for (int i = start; i < end; i++) {
            String normalized = normalizedLines.get(i);
            boolean blank = normalized.isEmpty();
            if (blank && previousBlank) {
                continue;
            }
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(normalized);
            previousBlank = blank;
        }
        return out.toString();
    }

    private static String extractJsonText(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return "";
        }
        if (element.isJsonPrimitive()) {
            return element.getAsJsonPrimitive().isString() ? element.getAsString() : "";
        }
        if (element.isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement child : element.getAsJsonArray()) {
                sb.append(extractJsonText(child));
            }
            return sb.toString();
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            StringBuilder sb = new StringBuilder();
            if (object.has("text") && object.get("text").isJsonPrimitive()) {
                sb.append(object.get("text").getAsString());
            }
            if (object.has("extra") && object.get("extra").isJsonArray()) {
                for (JsonElement child : object.getAsJsonArray("extra")) {
                    sb.append(extractJsonText(child));
                }
            }
            return sb.toString();
        }
        return "";
    }

    private static String valueString(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String s) {
            return s;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        return "";
    }

    private static int numberInt(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
