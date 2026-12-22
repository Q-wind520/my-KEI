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
    void reopenRequestRespectsStateAndClears() {
        FallbackSession session = new FallbackSession();
        session.requestReopen();
        assertFalse(session.wantsReopen());
        session.begin(true);
        session.requestReopen();
        assertTrue(session.wantsReopen());
        session.clearReopen();
        assertFalse(session.wantsReopen());
        session.reset();
        assertFalse(session.isActive());
        assertFalse(session.wantsReopen());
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
