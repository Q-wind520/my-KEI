package top.qwind.mykei.tool;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class PermissionLevelTest {
    @Test
    void parsesLowercaseIds() {
        assertEquals(Optional.of(PermissionLevel.OBSERVE), PermissionLevel.fromId("observe"));
        assertEquals(Optional.of(PermissionLevel.PLAY), PermissionLevel.fromId("play"));
        assertEquals(Optional.of(PermissionLevel.OPERATOR), PermissionLevel.fromId("operator"));
    }

    @Test
    void parseOrDefaultFallsBackForUnknownValues() {
        assertEquals(PermissionLevel.PLAY, PermissionLevel.parseOrDefault("play", PermissionLevel.OBSERVE));
        assertEquals(PermissionLevel.OBSERVE, PermissionLevel.parseOrDefault("bogus", PermissionLevel.OBSERVE));
        assertEquals(PermissionLevel.OBSERVE, PermissionLevel.parseOrDefault(null, PermissionLevel.OBSERVE));
        assertEquals(PermissionLevel.OPERATOR, PermissionLevel.parseOrDefault("OPERATOR", PermissionLevel.OPERATOR));
    }

    @Test
    void rejectsUnknownAndNonLowercaseIds() {
        assertEquals(Optional.empty(), PermissionLevel.fromId("PLAY"));
        assertEquals(Optional.empty(), PermissionLevel.fromId("op"));
        assertEquals(Optional.empty(), PermissionLevel.fromId(null));
        assertFalse(PermissionLevel.isValidId("admin"));
        assertTrue(PermissionLevel.isValidId("observe"));
    }
}
