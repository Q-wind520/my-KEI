package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ServerActionSchedulerTest {
    @Test
    void waitsUntilConditionBecomesTrue() throws Exception {
        ServerActionScheduler scheduler = new ServerActionScheduler();
        AtomicLong now = new AtomicLong(0);
        AtomicBoolean ready = new AtomicBoolean(false);
        CompletableFuture<Boolean> future = scheduler.await(ready::get, 1000, () -> false, now::get);
        assertFalse(future.isDone());
        now.addAndGet(100);
        scheduler.tick();
        assertFalse(future.isDone());
        assertEquals(1, scheduler.pendingCount());
        ready.set(true);
        scheduler.tick();
        assertTrue(future.get(1, TimeUnit.SECONDS));
        assertEquals(0, scheduler.pendingCount());
    }

    @Test
    void cancellationAndTimeoutCompleteFalse() throws Exception {
        ServerActionScheduler scheduler = new ServerActionScheduler();
        AtomicLong now = new AtomicLong(0);
        AtomicBoolean cancel = new AtomicBoolean(false);
        CompletableFuture<Boolean> cancelled = scheduler.await(() -> false, 1000, cancel::get, now::get);
        CompletableFuture<Boolean> timedOut = scheduler.await(() -> false, 50, () -> false, now::get);
        cancel.set(true);
        now.addAndGet(60_000_000L);
        scheduler.tick();
        assertFalse(cancelled.get(1, TimeUnit.SECONDS));
        assertFalse(timedOut.get(1, TimeUnit.SECONDS));
        assertEquals(0, scheduler.pendingCount());
    }

    @Test
    void completesMixedWaitsAndSurvivesBadCondition() throws Exception {
        ServerActionScheduler scheduler = new ServerActionScheduler();
        AtomicLong now = new AtomicLong(0);
        CompletableFuture<Boolean> ok = scheduler.await(() -> true, 1000, () -> false, now::get);
        CompletableFuture<Boolean> boom = scheduler.await(() -> {
            throw new IllegalStateException("bad condition");
        }, 1000, () -> false, now::get);
        CompletableFuture<Boolean> timeout = scheduler.await(() -> false, 10, () -> false, now::get);
        now.addAndGet(20_000_000L);
        scheduler.tick();
        assertTrue(ok.get(1, TimeUnit.SECONDS));
        assertTrue(boom.isDone());
        assertFalse(boom.get(1, TimeUnit.SECONDS));
        assertFalse(timeout.get(1, TimeUnit.SECONDS));
        assertEquals(0, scheduler.pendingCount());
    }

    @Test
    void externallyCancelledFutureIsCleanedUpOnTick() {
        ServerActionScheduler scheduler = new ServerActionScheduler();
        AtomicLong now = new AtomicLong(0);
        CompletableFuture<Boolean> future = scheduler.await(() -> false, 1000, () -> false, now::get);
        future.cancel(true);
        scheduler.tick();
        assertEquals(0, scheduler.pendingCount());
    }

    @Test
    void cancelAllFailsPendingWaitsWithError() {
        ServerActionScheduler scheduler = new ServerActionScheduler();
        AtomicLong now = new AtomicLong(0);
        CompletableFuture<Boolean> first = scheduler.await(() -> false, 1000, () -> false, now::get);
        CompletableFuture<Boolean> second = scheduler.await(() -> false, 1000, () -> false, now::get);
        scheduler.cancelAll("Integrated server stopped");
        assertEquals(0, scheduler.pendingCount());
        assertTrue(first.isCompletedExceptionally());
        assertTrue(second.isCompletedExceptionally());
    }
}
