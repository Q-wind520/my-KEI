package top.qwind.mykei.tool.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CommandTextTest {
    @Test
    void stripsOneLeadingSlashAndTrims() {
        assertEquals("give @s diamond 1", CommandText.normalize("/give @s diamond 1"));
        assertEquals("time set day", CommandText.normalize("  /time set day  "));
        assertEquals("/foo", CommandText.normalize("//foo"));
        assertEquals("say hi", CommandText.normalize("say hi"));
    }

    @Test
    void rejectsEmptyAndTooLongCommands() {
        assertThrows(IllegalArgumentException.class, () -> CommandText.normalize(null));
        assertThrows(IllegalArgumentException.class, () -> CommandText.normalize("   "));
        assertThrows(IllegalArgumentException.class, () -> CommandText.normalize("/"));
        assertThrows(IllegalArgumentException.class, () -> CommandText.normalize("a".repeat(4097)));
        assertEquals(4096, CommandText.normalize("a".repeat(4096)).length());
    }
}
