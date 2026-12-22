package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SingleplayerGuardTest {
    @Test
    void allowsOnlyIntegratedServerWithSingleOnlinePlayer() {
        assertTrue(SingleplayerGuard.isPrivateSingleplayer(true, 1));
        assertFalse(SingleplayerGuard.isPrivateSingleplayer(false, 1));
        assertFalse(SingleplayerGuard.isPrivateSingleplayer(true, 2));
        assertFalse(SingleplayerGuard.isPrivateSingleplayer(true, 0));
        assertFalse(SingleplayerGuard.isPrivateSingleplayer(false, 0));
    }
}
