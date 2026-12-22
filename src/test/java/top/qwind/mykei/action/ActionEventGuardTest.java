package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ActionEventGuardTest {
    @Test
    void recordsAndExpiresDeniedActions() throws Exception {
        ActionEventGuard.clear();
        assertFalse(ActionEventGuard.wasDeniedRecently("block.use", "1,2,3", 1_000_000_000L));
        ActionEventGuard.recordDenied("block.use", "1,2,3");
        assertTrue(ActionEventGuard.wasDeniedRecently("block.use", "1,2,3", 1_000_000_000L));
        assertFalse(ActionEventGuard.wasDeniedRecently("block.use", "4,5,6", 1_000_000_000L));
        assertFalse(ActionEventGuard.wasDeniedRecently("entity.attack", "1,2,3", 1_000_000_000L));
        assertFalse(ActionEventGuard.wasDeniedRecently("block.use", "1,2,3", 0));
        Thread.sleep(2);
        assertFalse(ActionEventGuard.wasDeniedRecently("block.use", "1,2,3", 1));
        ActionEventGuard.clear();
    }
}
