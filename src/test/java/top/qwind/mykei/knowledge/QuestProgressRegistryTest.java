package top.qwind.mykei.knowledge;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class QuestProgressRegistryTest {
    private static QuestProgressProvider.QuestProgress value(String id, boolean started, boolean completed,
                                                            int percent) {
        return new QuestProgressProvider.QuestProgress("fake", id, started, completed, percent, 1000L,
                completed ? 2000L : 0L, completed);
    }

    @Test
    void usesFirstAvailableProviderAndHandlesUnavailableOrErroringOnes() {
        QuestProgressProvider unavailable = new QuestProgressProvider() {
            @Override public String id() { return "disabled"; }
            @Override public boolean available() { return false; }
            @Override public Map<String, QuestProgress> progress(Collection<String> ids) { return Map.of(); }
        };
        QuestProgressProvider working = new QuestProgressProvider() {
            @Override public String id() { return "fake"; }
            @Override public boolean available() { return true; }
            @Override public Map<String, QuestProgress> progress(Collection<String> ids) {
                return Map.of("A", value("A", true, true, 100));
            }
            @Override public Optional<JsonObject> currentScreen() {
                JsonObject out = new JsonObject();
                out.addProperty("viewedQuestId", "A");
                return Optional.of(out);
            }
        };
        QuestProgressRegistry registry = new QuestProgressRegistry(List.of(unavailable, working));
        QuestProgressRegistry.Snapshot snapshot = registry.read(List.of("A"));
        assertTrue(snapshot.available());
        assertEquals("fake", snapshot.provider());
        assertEquals(100, snapshot.progress().get("A").progressPercent());
        assertEquals("A", registry.currentScreen().orElseThrow().get("viewedQuestId").getAsString());

        QuestProgressProvider broken = new QuestProgressProvider() {
            @Override public String id() { return "broken"; }
            @Override public boolean available() { return true; }
            @Override public Map<String, QuestProgress> progress(Collection<String> ids) {
                throw new IllegalStateException("not synced");
            }
        };
        QuestProgressRegistry.Snapshot failed = new QuestProgressRegistry(List.of(broken)).read(List.of("A"));
        assertFalse(failed.available());
        assertEquals("broken", failed.provider());
        assertEquals("not synced", failed.error());
    }

    @Test
    void formatsProgressAndParsesHexQuestIds() {
        QuestProgressProvider.QuestProgress value = value("A", true, true, 150);
        assertEquals(100, value.progressPercent());
        JsonObject json = new JsonObject();
        value.writeTo(json);
        assertTrue(json.get("completed").getAsBoolean());
        assertEquals("fake", json.get("progressProvider").getAsString());
        assertTrue(json.has("completedAt"));
        assertTrue(json.get("unclaimedRewards").getAsBoolean());
        assertEquals(1L, FtbQuestsProgressProvider.parseQuestId("0000000000000001"));
        assertEquals("0000000000000001", FtbQuestsProgressProvider.formatQuestId(1L));
        assertEquals(Long.parseUnsignedLong("0654B76C306712BE", 16),
                FtbQuestsProgressProvider.parseQuestId("0x0654b76c306712be"));
        assertThrows(IllegalArgumentException.class, () -> FtbQuestsProgressProvider.parseQuestId("xyz"));
        assertEquals("ftbquests", new FtbQuestsProgressProvider().id());
        assertFalse(new FtbQuestsProgressProvider().available());
    }
}
