package top.qwind.mykei.action;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

public final class ServerActionScheduler {
    public static final ServerActionScheduler INSTANCE = new ServerActionScheduler();

    private static final class Wait {
        final BooleanSupplier condition;
        final BooleanSupplier cancelled;
        final LongSupplier clock;
        final long startNanos;
        final long timeoutNanos;
        final CompletableFuture<Boolean> future;

        Wait(BooleanSupplier condition, BooleanSupplier cancelled, LongSupplier clock, long timeoutMs,
             CompletableFuture<Boolean> future) {
            this.condition = condition;
            this.cancelled = cancelled;
            this.clock = clock;
            this.startNanos = clock.getAsLong();
            long timeout = Math.max(0L, timeoutMs);
            this.timeoutNanos = timeout > Long.MAX_VALUE / 1_000_000L ? Long.MAX_VALUE : timeout * 1_000_000L;
            this.future = future;
        }
    }

    private final List<Wait> waits = new ArrayList<>();

    public CompletableFuture<Boolean> await(BooleanSupplier condition, long timeoutMs, BooleanSupplier cancelled) {
        return await(condition, timeoutMs, cancelled, System::nanoTime);
    }

    CompletableFuture<Boolean> await(BooleanSupplier condition, long timeoutMs, BooleanSupplier cancelled,
                                     LongSupplier clock) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        LongSupplier effectiveClock = clock == null ? System::nanoTime : clock;
        Wait wait = new Wait(condition == null ? () -> false : condition,
                cancelled == null ? () -> false : cancelled, effectiveClock, timeoutMs, future);
        synchronized (waits) {
            waits.add(wait);
        }
        future.whenComplete((value, error) -> {
            if (future.isCancelled()) {
                synchronized (waits) {
                    waits.remove(wait);
                }
            }
        });
        return future;
    }

    public void tick() {
        List<Wait> snapshot;
        synchronized (waits) {
            snapshot = new ArrayList<>(waits);
        }
        List<Wait> decided = new ArrayList<>();
        List<Wait> remove = new ArrayList<>();
        for (Wait wait : snapshot) {
            if (wait.future.isDone()) {
                remove.add(wait);
                continue;
            }
            boolean cancelled = false;
            try {
                cancelled = wait.cancelled.getAsBoolean();
            } catch (Throwable ignored) {
            }
            if (cancelled) {
                wait.future.complete(false);
                decided.add(wait);
                continue;
            }
            boolean ready = false;
            try {
                ready = wait.condition.getAsBoolean();
            } catch (Throwable ignored) {
                wait.future.complete(false);
                decided.add(wait);
                continue;
            }
            if (ready) {
                wait.future.complete(true);
                decided.add(wait);
                continue;
            }
            long now = wait.clock.getAsLong();
            long elapsed = now - wait.startNanos;
            if (elapsed < 0) {
                elapsed = 0;
            }
            if (elapsed >= wait.timeoutNanos) {
                wait.future.complete(false);
                decided.add(wait);
            }
        }
        if (!decided.isEmpty()) {
            synchronized (waits) {
                waits.removeAll(decided);
            }
        }
        if (!remove.isEmpty()) {
            synchronized (waits) {
                waits.removeAll(remove);
            }
        }
    }

    public int pendingCount() {
        synchronized (waits) {
            return waits.size();
        }
    }

    public void cancelAll(String reason) {
        List<Wait> snapshot;
        synchronized (waits) {
            snapshot = new ArrayList<>(waits);
            waits.clear();
        }
        IllegalStateException error = new IllegalStateException(
                reason == null || reason.isBlank() ? "Server action cancelled" : reason);
        for (Wait wait : snapshot) {
            if (!wait.future.isDone()) {
                wait.future.completeExceptionally(error);
            }
        }
    }
}
