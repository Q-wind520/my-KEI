package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FallbackSessionTest {
    @Test
    void inactiveSessionCannotReopen() {
        FallbackSession session = new FallbackSession();
        assertFalse(session.isActive());
        assertFalse(session.keiWasOpen());
        assertFalse(session.canReopenKei());
    }

    @Test
    void beginWithKeiOpenAllowsReopen() {
        FallbackSession session = new FallbackSession();
        session.begin(true);
        assertTrue(session.isActive());
        assertTrue(session.keiWasOpen());
        assertTrue(session.canReopenKei());
        session.close();
        assertFalse(session.isActive());
        assertFalse(session.keiWasOpen());
        assertFalse(session.canReopenKei());
    }

    @Test
    void beginWithoutKeiDoesNotAllowReopen() {
        FallbackSession session = new FallbackSession();
        session.begin(false);
        assertTrue(session.isActive());
        assertFalse(session.keiWasOpen());
        assertFalse(session.canReopenKei());
        session.reset();
        assertFalse(session.isActive());
    }

    @Test
    void repeatedBeginDoesNotOverwriteOriginalKeiFlag() {
        FallbackSession first = new FallbackSession();
        first.begin(false);
        first.begin(true);
        assertFalse(first.keiWasOpen());
        assertFalse(first.canReopenKei());

        FallbackSession second = new FallbackSession();
        second.begin(true);
        second.begin(false);
        assertTrue(second.keiWasOpen());
        assertTrue(second.canReopenKei());
    }

    @Test
    void linkTransitionWithoutToolActivityDoesNotBeginFallback() {
        FallbackSession session = new FallbackSession();
        Object other = new Object();
        assertEquals(FallbackSession.TickAction.NONE,
                session.onTick(true, other, false, false, false, false));
        assertFalse(session.isActive());
    }

    @Test
    void manualUnexpectedScreenDuringTurnResetsWithoutReopen() {
        FallbackSession session = new FallbackSession();
        Object chest = new Object();
        Object other = new Object();
        session.begin(true, chest);
        assertEquals(FallbackSession.TickAction.NONE,
                session.onTick(false, other, false, true, false, false));
        assertFalse(session.isActive());
    }

    @Test
    void toolDrivenUnexpectedScreenCanBeAdopted() {
        FallbackSession session = new FallbackSession();
        Object chest = new Object();
        Object crafting = new Object();
        session.begin(true, chest);
        assertEquals(FallbackSession.TickAction.NONE,
                session.onTick(false, crafting, false, true, true, false));
        assertTrue(session.isActive());
        assertFalse(session.isUnexpectedScreen(crafting));
    }

    @Test
    void fastCloseAfterTurnFinishesReopensKei() {
        FallbackSession session = new FallbackSession();
        Object chest = new Object();
        session.begin(true, chest);
        assertEquals(FallbackSession.TickAction.REOPEN_KEI,
                session.onTick(false, null, false, false, false, false));
        assertFalse(session.isActive());
    }

    @Test
    void closeWhileTurnRunningWaitsThenReopens() {
        FallbackSession session = new FallbackSession();
        Object chest = new Object();
        session.begin(true, chest);
        assertEquals(FallbackSession.TickAction.NONE,
                session.onTick(false, null, false, true, false, false));
        assertTrue(session.isActive());
        assertEquals(FallbackSession.TickAction.REOPEN_KEI,
                session.onTick(false, null, false, false, false, false));
        assertFalse(session.isActive());
    }

    @Test
    void manualNavigationAfterTurnEndResets() {
        FallbackSession session = new FallbackSession();
        Object chest = new Object();
        Object pause = new Object();
        session.begin(true, chest);
        assertEquals(FallbackSession.TickAction.NONE,
                session.onTick(false, pause, false, false, false, false));
        assertFalse(session.isActive());
        assertEquals(FallbackSession.TickAction.NONE,
                session.onTick(false, null, false, false, false, false));
    }

    @Test
    void tracksExpectedFallbackScreenToDetectManualNavigation() {
        FallbackSession session = new FallbackSession();
        Object chest = new Object();
        Object other = new Object();
        session.begin(true, chest);
        assertFalse(session.isUnexpectedScreen(null));
        assertFalse(session.isUnexpectedScreen(chest));
        assertTrue(session.isUnexpectedScreen(other));
        session.reset();
        assertFalse(session.isUnexpectedScreen(other));
    }
}
