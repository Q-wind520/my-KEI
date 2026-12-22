package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ClientActionGateTest {
    @Test
    void gameplayInputCancelsWhenNoScreenOrDuringFallbackScreen() {
        assertFalse(ClientActionGate.shouldCancelOnGameplayInput(false, false, false, false, false));
        assertTrue(ClientActionGate.shouldCancelOnGameplayInput(true, false, false, false, false));
        assertFalse(ClientActionGate.shouldCancelOnGameplayInput(true, true, false, false, false));
        assertTrue(ClientActionGate.shouldCancelOnGameplayInput(true, true, false, false, true));
        assertFalse(ClientActionGate.shouldCancelOnGameplayInput(true, true, true, false, true));
        assertFalse(ClientActionGate.shouldCancelOnGameplayInput(true, true, false, true, true));
    }
}
