package top.qwind.mykei.i18n;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class LangFilesTest {
    private static JsonObject load(String lang) throws Exception {
        String path = "assets/mykei/lang/" + lang + ".json";
        try (InputStream in = LangFilesTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(in, "missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static Set<String> keys(JsonObject object) {
        Set<String> keys = new TreeSet<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            keys.add(entry.getKey());
        }
        return keys;
    }

    private static List<String> placeholders(String value) {
        List<String> found = new ArrayList<>();
        Matcher matcher = Pattern.compile("%(?:\\d+\\$)?[sd%]").matcher(value == null ? "" : value);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        found.sort(String::compareTo);
        return found;
    }

    @Test
    void englishChineseAndRussianLangFilesHaveSameKeysAndRequiredUiKeys() throws Exception {
        JsonObject en = load("en_us");
        JsonObject zh = load("zh_cn");
        JsonObject ru = load("ru_ru");
        Set<String> enKeys = keys(en);
        Set<String> zhKeys = keys(zh);
        Set<String> ruKeys = keys(ru);
        assertEquals(enKeys, zhKeys);
        assertEquals(enKeys, ruKeys);
        List<String> required = List.of(
                "key.categories.mykei", "key.mykei.open",
                "kei.permission.observe", "kei.permission.play", "kei.permission.operator",
                "kei.status.idle", "kei.status.thinking", "kei.status.stopping",
                "kei.status.confirmation", "kei.status.activity",
                "kei.header.meta", "kei.sidebar.sessions", "kei.chat.new_title",
                "kei.chat.empty_hint", "kei.chat.prefix.user", "kei.chat.prefix.assistant",
                "kei.chat.prefix.tool", "kei.chat.activity",
                "kei.input.hint", "kei.input.placeholder",
                "kei.button.send", "kei.button.stop", "kei.button.new_chat", "kei.button.delete_chat",
                "kei.confirm.title", "kei.button.allow_once", "kei.button.allow_session",
                "kei.button.once", "kei.button.session", "kei.button.deny",
                "kei.sidebar.status", "kei.sidebar.player", "kei.sidebar.system",
                "kei.status.context", "kei.status.kv", "kei.status.kv_empty",
                "kei.status.turns", "kei.status.sources",
                "kei.sidebar.not_in_world", "kei.sidebar.not_available", "kei.sidebar.empty",
                "kei.player.name", "kei.player.vitals", "kei.player.inventory",
                "kei.player.position", "kei.player.view",
                "kei.direction.north", "kei.direction.south", "kei.direction.east",
                "kei.direction.west", "kei.direction.up", "kei.direction.down",
                "kei.system.game", "kei.system.cpu", "kei.system.gpu", "kei.system.memory",
                "kei.sidebar.context.label",
                "kei.sidebar.context.value",
                "kei.sidebar.kv.label",
                "kei.sidebar.kv.value",
                "kei.sidebar.kv.empty",
                "kei.sidebar.turns.label",
                "kei.sidebar.turns.speed",
                "kei.sidebar.turns.duration",
                "kei.sidebar.turns.ttft",
                "kei.sidebar.turns.count",
                "kei.sidebar.sources.label",
                "kei.sidebar.sources.chat",
                "kei.sidebar.sources.user",
                "kei.sidebar.sources.assistant",
                "kei.sidebar.sources.tools",
                "kei.sidebar.sources.system",
                "kei.sidebar.player.name_label",
                "kei.sidebar.player.health_label",
                "kei.sidebar.player.absorption",
                "kei.sidebar.player.armor_label",
                "kei.sidebar.player.food_label",
                "kei.sidebar.player.inventory_label",
                "kei.sidebar.player.slots_value",
                "kei.sidebar.player.items_value",
                "kei.sidebar.player.held_label",
                "kei.sidebar.player.position_label",
                "kei.sidebar.player.view_label",
                "kei.sidebar.player.angles",
                "kei.sidebar.system.fps_label",
                "kei.sidebar.system.tps_label",
                "kei.sidebar.system.online_label",
                "kei.sidebar.system.cpu_label",
                "kei.sidebar.system.cores_value",
                "kei.sidebar.system.load_label",
                "kei.sidebar.system.gpu_label",
                "kei.sidebar.system.memory_label",
                "kei.sidebar.system.system_ram_label",
                "kei.sidebar.system.java_ram_label",
                "kei.button.settings", "kei.settings.title",
                "kei.settings.tab.api", "kei.settings.tab.appearance", "kei.settings.tab.about",
                "kei.settings.provider.deepseek", "kei.settings.provider.openai",
                "kei.settings.save", "kei.settings.saved",
                "kei.settings.theme.title", "kei.settings.font.title", "kei.settings.font_size.title",
                "kei.settings.about.name", "kei.settings.sponsor.kofi",
                "kei.settings.tab.permissions", "kei.settings.permissions.title",
                "kei.settings.permissions.observe", "kei.settings.permissions.play",
                "kei.settings.permissions.operator", "kei.settings.permissions.observe.desc",
                "kei.settings.permissions.play.desc", "kei.settings.permissions.operator.desc",
                "kei.settings.permissions.warning", "kei.settings.permissions.confirm_on",
                "kei.settings.permissions.confirm_off", "kei.settings.permissions.saved",
                "kei.confirm.operator_warning", "kei.action.hud", "kei.action.blocked", "kei.action.cancelled");
        for (String key : required) {
            assertTrue(enKeys.contains(key), "en missing " + key);
            assertFalse(en.get(key).getAsString().isBlank(), "en blank " + key);
            assertFalse(zh.get(key).getAsString().isBlank(), "zh blank " + key);
            assertFalse(ru.get(key).getAsString().isBlank(), "ru blank " + key);
        }
        assertNotEquals(en.get("kei.button.send").getAsString(), zh.get("kei.button.send").getAsString());
        assertNotEquals(en.get("kei.sidebar.sessions").getAsString(), zh.get("kei.sidebar.sessions").getAsString());
        assertNotEquals(en.get("kei.status.idle").getAsString(), zh.get("kei.status.idle").getAsString());
        assertNotEquals(en.get("kei.button.send").getAsString(), ru.get("kei.button.send").getAsString());
        assertNotEquals(en.get("kei.sidebar.sessions").getAsString(), ru.get("kei.sidebar.sessions").getAsString());
        assertNotEquals(en.get("kei.status.idle").getAsString(), ru.get("kei.status.idle").getAsString());
        for (String key : enKeys) {
            assertEquals(placeholders(en.get(key).getAsString()), placeholders(ru.get(key).getAsString()),
                    "ru placeholder mismatch: " + key);
            assertEquals(placeholders(en.get(key).getAsString()), placeholders(zh.get(key).getAsString()),
                    "zh placeholder mismatch: " + key);
        }
    }
}
