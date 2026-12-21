package top.qwind.mykei.knowledge;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FtbQuestParserTest {
    private static final String GROUPS = """
            {
              chapter_groups: [
                { id: "18F0ED1F9A002C08", title: "&9主线流程&9" }
                { id: "0D5BFFD0A5E49312", title: "&9指导 \\\\& 帮助&9" }
              ]
            }
            """;

    private static final String CHAPTER = """
            {
              filename: "genesis"
              group: "18F0ED1F9A002C08"
              icon: "gtceu:vacuum_tube"
              id: "0654B76C306712BE"
              order_index: 0
              quests: [
                {
                  dependencies: ["AAA"]
                  description: [
                    "&9Monifactory&r 主要在 &b和平模式&r 中游玩。"
                    ""
                    "[\\"\\",{\\"color\\":\\"blue\\",\\"text\\":\\"点击任务书提问\\"}]"
                    "{@pagebreak}"
                    "第二页说明 &6虚空世界蛋糕&r。"
                  ]
                  icon: "minecraft:cake"
                  id: "BBB"
                  tasks: [{
                    id: "T1"
                    item: {
                      Count: 1
                      id: "itemfilters:or"
                      tag: { items: [{ Count: 1b, id: "gtceu:lv_centrifuge" }, { Count: 1b, id: "gtceu:lv_macerator" }] }
                    }
                    type: "item"
                  }]
                  title: "&9起源"
                  x: 0.0d
                  y: 0.0d
                }
                {
                  description: ["收集 &6圆石&r 与 &b处理器&r。"]
                  id: "CCC"
                  tasks: [
                    {
                      id: "T3"
                      item: {
                        Count: 1
                        id: "itemfilters:tag"
                        tag: { value: "forge:cobblestone" }
                      }
                      title: "圆石"
                      type: "item"
                    }
                    {
                      id: "T4"
                      item: {
                        Count: 1
                        id: "hostilenetworks:data_model"
                        tag: { data_model: { id: "hostilenetworks:blaze" } }
                      }
                      type: "item"
                    }
                    { id: "T5", dimension: "minecraft:the_end", type: "dimension" }
                    { id: "T6", type: "observation", to_observe: "minecraft:budding_amethyst" }
                    { id: "T7", xp_levels: 5, type: "xp_levels" }
                    { id: "T8", gamestage: "doBoilers", type: "gamestage" }
                  ]
                  title: "资源任务"
                }
                {
                  id: "AAA"
                  rewards: [{ id: "R1", xp: 5, type: "xp" }, { id: "R2", item: "minecraft:cake", count: 1, type: "item" }]
                  tasks: [{ id: "T2", title: "已确认", type: "checkmark" }]
                  title: "本整合包处于beta阶段！"
                  subtitle: "前沿技术！"
                }
              ]
            }
            """;

    @Test
    void parsesGroupsChapterAndQuestsWithCleanText() {
        Map<String, String> groups = FtbQuestParser.parseChapterGroups(GROUPS);
        assertEquals("主线流程", groups.get("18F0ED1F9A002C08"));
        assertEquals("指导 & 帮助", groups.get("0D5BFFD0A5E49312"));

        FtbQuestParser.Chapter chapter = FtbQuestParser.parseChapter("genesis", CHAPTER, groups);
        assertEquals("genesis", chapter.filename());
        assertEquals("主线流程", chapter.groupTitle());
        assertEquals(0, chapter.orderIndex());
        assertEquals(3, chapter.quests().size());

        FtbQuestParser.Quest beta = chapter.quests().get(0);
        assertEquals("BBB", beta.id());
        assertEquals("起源", beta.title());
        assertEquals(List.of("AAA"), beta.dependencies());
        assertTrue(beta.description().contains("Monifactory 主要在 和平模式 中游玩。\n\n点击任务书提问"));
        assertTrue(beta.description().contains("点击任务书提问"));
        assertTrue(beta.description().contains("第二页说明 虚空世界蛋糕。"));
        assertFalse(beta.description().contains("&"));
        assertEquals(List.of("gtceu:lv_centrifuge / gtceu:lv_macerator"), beta.tasks());

        FtbQuestParser.Quest resources = chapter.quests().get(1);
        assertEquals("资源任务", resources.title());
        assertEquals(List.of("圆石 — #forge:cobblestone", "hostilenetworks:data_model",
                "Dimension: minecraft:the_end", "Observe: minecraft:budding_amethyst",
                "XP levels: 5", "Game stage: doBoilers"), resources.tasks());

        FtbQuestParser.Quest intro = chapter.quests().get(2);
        assertEquals("本整合包处于beta阶段！", intro.title());
        assertEquals("前沿技术！", intro.subtitle());
        assertEquals(List.of("已确认"), intro.tasks());
        assertEquals(2, intro.rewards().size());
        assertTrue(intro.rewards().get(0).contains("XP: 5"));
        assertTrue(intro.rewards().get(1).contains("minecraft:cake"));
    }

    @Test
    void indexSearchesQuestsAndListsChapters() {
        Map<String, String> groups = FtbQuestParser.parseChapterGroups(GROUPS);
        FtbQuestParser.Chapter chapter = FtbQuestParser.parseChapter("genesis", CHAPTER, groups);
        FtbQuestIndex index = new FtbQuestIndex(List.of(chapter));

        List<JsonObject> results = index.search("虚空世界蛋糕", 5);
        assertEquals(1, results.size());
        JsonObject first = results.get(0);
        assertEquals("BBB", first.get("id").getAsString());
        assertEquals("genesis", first.get("chapter").getAsString());
        assertEquals("主线流程", first.get("group").getAsString());
        assertEquals("起源", first.get("title").getAsString());
        JsonArray tasks = first.getAsJsonArray("tasks");
        assertTrue(tasks.get(0).getAsString().contains("lv_centrifuge"));
        JsonArray deps = first.getAsJsonArray("dependencies");
        assertEquals("本整合包处于beta阶段！", deps.get(0).getAsString());

        assertEquals(1, index.search("beta阶段", 5).size());
        assertTrue(index.search("不存在的关键词", 5).isEmpty());

        List<JsonObject> summaries = index.chapterSummaries(10);
        assertEquals(1, summaries.size());
        assertEquals("genesis", summaries.get(0).get("file").getAsString());
        assertEquals(3, summaries.get(0).get("questCount").getAsInt());

        Optional<JsonObject> detail = index.chapter("genesis");
        assertTrue(detail.isPresent());
        JsonArray quests = detail.get().getAsJsonArray("quests");
        assertEquals(3, quests.size());
        assertEquals("起源", quests.get(0).getAsJsonObject().get("title").getAsString());
        assertEquals("资源任务", quests.get(1).getAsJsonObject().get("title").getAsString());
        assertTrue(quests.get(1).getAsJsonObject().get("description").getAsString().contains("圆石"));
        assertTrue(index.chapter("missing").isEmpty());

        Optional<JsonObject> page = index.chapter("genesis", 1, 1);
        assertTrue(page.isPresent());
        assertEquals(3, page.get().get("questCount").getAsInt());
        assertEquals(1, page.get().get("returned").getAsInt());
        assertEquals(2, page.get().get("nextOffset").getAsInt());
        assertTrue(page.get().get("hasMore").getAsBoolean());
        assertEquals("资源任务", page.get().getAsJsonArray("quests").get(0).getAsJsonObject()
                .get("title").getAsString());
    }
}
