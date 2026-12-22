package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ActionEventGuardTest {
    @Test
    void recordsAndConsumesDeniedActionsPerInvocation() {
        ActionEventGuard.clear();
        assertFalse(ActionEventGuard.consumeDenied("block.use", "1,2,3"));
        ActionEventGuard.recordDenied("block.use", "1,2,3");
        assertTrue(ActionEventGuard.consumeDenied("block.use", "1,2,3"));
        assertFalse(ActionEventGuard.consumeDenied("block.use", "1,2,3"));
        assertFalse(ActionEventGuard.consumeDenied("entity.attack", "1,2,3"));

        ActionEventGuard.recordDenied("entity.attack", "7");
        ActionEventGuard.clear("entity.attack", "7");
        assertFalse(ActionEventGuard.consumeDenied("entity.attack", "7"));

        ActionEventGuard.recordDenied("entity.interact", "7");
        assertTrue(ActionEventGuard.wasDeniedRecently("entity.interact", "7", 1));
        assertFalse(ActionEventGuard.wasDeniedRecently("entity.interact", "7", 1));
        ActionEventGuard.clear();
    }
}
