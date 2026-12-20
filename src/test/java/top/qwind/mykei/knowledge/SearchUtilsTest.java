package top.qwind.mykei.knowledge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchUtilsTest {
    private static List<ItemEntry> items() {
        return List.of(
                new ItemEntry("minecraft:iron_ingot", "Iron Ingot", "minecraft", List.of("forge:ingots/iron"), 64),
                new ItemEntry("minecraft:iron_ore", "Iron Ore", "minecraft", List.of(), 64),
                new ItemEntry("minecraft:diamond_pickaxe", "Diamond Pickaxe", "minecraft", List.of(), 1),
                new ItemEntry("minecraft:iron_pickaxe", "Iron Pickaxe", "minecraft", List.of(), 1),
                new ItemEntry("minecraft:stick", "Stick", "minecraft", List.of(), 64),
                new ItemEntry("example:steel_ingot", "钢锭", "example", List.of(), 64)
        );
    }

    private static List<String> top(String query, int limit) {
        return items().stream()
                .filter(item -> item.score(query) > 0)
                .sorted(Comparator.comparingInt((ItemEntry item) -> item.score(query)).reversed()
                        .thenComparing(ItemEntry::name))
                .limit(limit)
                .map(ItemEntry::name)
                .toList();
    }

    @Test
    void normalizesUnicodeAndWhitespace() {
        assertEquals("iron ingot", SearchUtils.normalize("  ＩＲＯＮ   Ingot "));
        assertEquals("", SearchUtils.normalize(null));
        assertEquals("铁锭", SearchUtils.normalize(" 铁锭 "));
    }

    @Test
    void tokenizesLatinAndCjk() {
        assertEquals(List.of("iron", "ingot"), SearchUtils.tokens("Iron Ingot"));
        assertEquals(List.of("钻石", "石镐"), SearchUtils.tokens("钻石镐"));
        assertEquals(List.of("铁"), SearchUtils.tokens("铁"));
        assertTrue(SearchUtils.tokens("").isEmpty());
        assertTrue(SearchUtils.tokens(null).isEmpty());
    }

    @Test
    void scoreRanksExactOverPrefixOverContains() {
        assertEquals(0, SearchUtils.score("", "iron ingot"));
        assertEquals(0, SearchUtils.score(null, "iron ingot"));
        int exact = SearchUtils.score("iron ingot", "Iron Ingot");
        int prefix = SearchUtils.score("iron", "Iron Ingot");
        int contains = SearchUtils.score("ingot", "Iron Ingot");
        int none = SearchUtils.score("gold", "Iron Ingot");
        assertTrue(exact > prefix);
        assertTrue(prefix > contains);
        assertTrue(contains > none);
        assertEquals(0, none);
    }

    @Test
    void ranksChineseAndEnglishQueries() {
        assertEquals("Iron Ingot", top("Iron Ingot", 5).get(0));
        assertEquals("Iron Ingot", top("minecraft:iron_ingot", 5).get(0));
        assertEquals("Diamond Pickaxe", top("diamond pickaxe", 5).get(0));
        assertEquals("钢锭", top("钢锭", 5).get(0));
        assertEquals(List.of("Iron Ingot", "Iron Ore"), top("iron", 2).stream().sorted().toList());
        assertTrue(top("nonexistent-xyz", 5).isEmpty());
    }

    @Test
    void itemEntryScoresNameIdAndTags() {
        ItemEntry iron = new ItemEntry("minecraft:iron_ingot", "铁锭", "minecraft", List.of("forge:ingots/iron"), 64);
        assertTrue(iron.score("铁锭") > 0);
        assertTrue(iron.score("minecraft:iron_ingot") > 0);
        assertTrue(iron.score("forge:ingots") > 0);
        assertEquals(0, iron.score("diamond"));
        assertTrue(iron.toJson().get("id").getAsString().equals("minecraft:iron_ingot"));
    }

    @Test
    void itemEntryMatchesAliasNamesFromOtherLanguages() {
        ItemEntry iron = new ItemEntry("minecraft:iron_ingot", "Iron Ingot", "minecraft", List.of(), 64,
                List.of("Iron Ingot", "铁锭"));
        assertTrue(iron.score("铁锭") > 0);
        assertTrue(iron.toJson().toString().contains("铁锭"));
    }
}
