package top.qwind.mykei.session;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionStoreTest {
    @Test
    void createsSavesLoadsAndListsSessions(@TempDir Path dir) throws Exception {
        SessionStore store = new SessionStore(dir.resolve("chats"));
        ChatSession session = store.create();
        assertFalse(session.id().isBlank());
        assertEquals("New Chat", session.title());
        assertTrue(session.messages().isEmpty());
        Path file = dir.resolve("chats").resolve(session.id() + ".jsonl");
        assertTrue(Files.exists(file));
        List<String> linesAfterCreate = Files.readAllLines(file);
        assertEquals(1, linesAfterCreate.size());
        JsonObject header = JsonParser.parseString(linesAfterCreate.get(0)).getAsJsonObject();
        assertEquals("session", header.get("type").getAsString());
        assertEquals(session.id(), header.get("id").getAsString());

        String longQuestion = "This is a very long question that should be truncated for the title";
        session.addUser(longQuestion, 1000L);
        assertEquals(24, session.title().length());
        assertTrue(longQuestion.startsWith(session.title()));
        session.addAssistant("hello there", 1100L);
        session.addTool("player.state", "ok", 1150L);
        session.addUser("second question", 1200L);
        assertTrue(session.title().startsWith("This is a very long que"));
        store.save(session);

        List<String> linesAfterSave = Files.readAllLines(file);
        assertEquals(linesAfterCreate, linesAfterSave.subList(0, linesAfterCreate.size()));
        assertEquals(linesAfterCreate.size() + 4, linesAfterSave.size());
        store.save(session);
        assertEquals(linesAfterSave.size(), Files.readAllLines(file).size());

        SessionStore reloaded = new SessionStore(dir.resolve("chats"));
        Optional<ChatSession> loaded = reloaded.load(session.id());
        assertTrue(loaded.isPresent());
        ChatSession copy = loaded.get();
        assertEquals(session.id(), copy.id());
        assertEquals(session.title(), copy.title());
        assertEquals(4, copy.messages().size());
        assertEquals("user", copy.messages().get(0).role());
        assertEquals(longQuestion, copy.messages().get(0).content());
        assertEquals("assistant", copy.messages().get(1).role());
        assertEquals("tool", copy.messages().get(2).role());
        assertEquals("player.state: ok", copy.messages().get(2).content());
        assertEquals(1200L, copy.updatedAt());
        assertEquals(List.of(session.id()), reloaded.list().stream().map(ChatSession::id).toList());
    }

    @Test
    void appendsOnlyNewMessagesWithoutRewritingPrefix(@TempDir Path dir) throws Exception {
        SessionStore store = new SessionStore(dir);
        ChatSession session = store.create();
        session.addUser("first", 10L);
        store.save(session);
        Path file = dir.resolve(session.id() + ".jsonl");
        List<String> prefix = Files.readAllLines(file);
        assertEquals(2, prefix.size());

        ChatSession loaded = store.load(session.id()).orElseThrow();
        loaded.addAssistant("second", 20L);
        store.save(loaded);
        List<String> after = Files.readAllLines(file);
        assertEquals(prefix, after.subList(0, prefix.size()));
        assertEquals(3, after.size());

        ChatSession reloaded = store.load(session.id()).orElseThrow();
        assertEquals(2, reloaded.messages().size());
        assertEquals("first", reloaded.messages().get(0).content());
        assertEquals("second", reloaded.messages().get(1).content());
        reloaded.addUser("third", 30L);
        store.save(reloaded);
        List<String> afterThird = Files.readAllLines(file);
        assertEquals(after, afterThird.subList(0, after.size()));
        assertEquals(4, afterThird.size());
        assertEquals(3, store.load(session.id()).orElseThrow().messages().size());
    }

    @Test
    void listsNewestUpdatedFirst(@TempDir Path dir) throws Exception {
        SessionStore store = new SessionStore(dir);
        ChatSession older = store.create();
        older.addUser("older", 100L);
        store.save(older);
        ChatSession newer = store.create();
        newer.addUser("newer", 200L);
        store.save(newer);
        List<ChatSession> list = store.list();
        assertEquals(2, list.size());
        assertEquals(newer.id(), list.get(0).id());
        assertEquals(older.id(), list.get(1).id());
    }

    @Test
    void deletesSessions(@TempDir Path dir) throws Exception {
        SessionStore store = new SessionStore(dir);
        ChatSession session = store.create();
        store.delete(session.id());
        assertTrue(store.load(session.id()).isEmpty());
        assertTrue(store.list().isEmpty());
        store.delete(session.id());
    }

    @Test
    void skipsCorruptFilesAndHandlesMissingDirectory(@TempDir Path dir) throws Exception {
        SessionStore missing = new SessionStore(dir.resolve("missing"));
        assertTrue(missing.list().isEmpty());
        ChatSession session = new SessionStore(dir).create();
        Files.writeString(dir.resolve("broken.jsonl"), "not-json{{{\n");
        List<ChatSession> list = new SessionStore(dir).list();
        assertEquals(1, list.size());
        assertEquals(session.id(), list.get(0).id());
        assertTrue(new SessionStore(dir).load("broken").isEmpty());
    }

    @Test
    void rejectsUnsafeIds(@TempDir Path dir) throws Exception {
        SessionStore store = new SessionStore(dir);
        ChatSession evil = ChatSession.create("../evil", 1L);
        assertThrows(IllegalArgumentException.class, () -> store.save(evil));
        assertThrows(IllegalArgumentException.class, () -> store.delete("../evil"));
        assertThrows(IllegalArgumentException.class, () -> store.delete("a/b"));
    }
}
