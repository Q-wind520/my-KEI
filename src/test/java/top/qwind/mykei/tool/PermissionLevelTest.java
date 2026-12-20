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
    void rejectsUnknownAndNonLowercaseIds() {
        assertEquals(Optional.empty(), PermissionLevel.fromId("PLAY"));
        assertEquals(Optional.empty(), PermissionLevel.fromId("op"));
        assertEquals(Optional.empty(), PermissionLevel.fromId(null));
        assertFalse(PermissionLevel.isValidId("admin"));
        assertTrue(PermissionLevel.isValidId("observe"));
    }

    @Test
    void idReturnsConfigValue() {
        assertEquals("observe", PermissionLevel.OBSERVE.id());
        assertEquals("play", PermissionLevel.PLAY.id());
        assertEquals("operator", PermissionLevel.OPERATOR.id());
    }
}
