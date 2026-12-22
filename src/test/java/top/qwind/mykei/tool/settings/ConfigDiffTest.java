package top.qwind.mykei.tool.settings;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ConfigDiffTest {
    @Test
    void identicalContentReportsNoChanges() {
        assertEquals("(no changes)", ConfigDiff.unified("a = 1\nb = 2\n", "a = 1\nb = 2\n", 200));
        assertEquals("(no changes)", ConfigDiff.unified(null, null, 200));
    }

    @Test
    void showsRemovedAndAddedLines() {
        String diff = ConfigDiff.unified("a = 1\nold = 2\nz = 3\n", "a = 1\nnew = 2\nz = 3\n", 200);
        assertTrue(diff.contains("- old = 2"), diff);
        assertTrue(diff.contains("+ new = 2"), diff);
        assertTrue(diff.contains("a = 1"));
        assertTrue(diff.contains("z = 3"));
    }

    @Test
    void truncatesAtMaxChars() {
        String diff = ConfigDiff.unified("a\n".repeat(50), "b\n".repeat(50), 20);
        assertTrue(diff.contains("truncated"));
        assertTrue(diff.length() <= 20 + "\n...(truncated)".length());
    }
}
