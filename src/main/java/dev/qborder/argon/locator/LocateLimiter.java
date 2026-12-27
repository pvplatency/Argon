package dev.qborder.argon.locator;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

final class LocateLimiter {
    record Snapshot(int active, int queued, int maxActive, int maxQueued) {
    }

    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition slotReady = lock.newCondition();

    private int maxActive;
    private int maxQueued;
    private int active;
    private int admitted;

    LocateLimiter(int maxActive, int maxQueued) {
        update(maxActive, maxQueued);
    }

    void update(int maxActive, int maxQueued) {
        if (maxActive < 1) {
            throw new IllegalArgumentException("maxActive must be at least 1");
        }
        if (maxQueued < 0) {
            throw new IllegalArgumentException("maxQueued cannot be negative");
        }
        lock.lock();
        try {
            this.maxActive = maxActive;
            this.maxQueued = maxQueued;
            slotReady.signalAll();
        } finally {
            lock.unlock();
        }
    }

    boolean tryAdmit() {
        lock.lock();
        try {
            if (admitted >= maxActive + maxQueued) {
                return false;
            }
            admitted++;
            return true;
        } finally {
            lock.unlock();
        }
    }

    FutureTask<Void> wrap(CompletableFuture<?> result, Runnable task) {
        return new LimitedTask(result, task);
    }

    Snapshot snapshot() {
        lock.lock();
        try {
            return new Snapshot(active, admitted - active, maxActive, maxQueued);
        } finally {
            lock.unlock();
        }
    }

    private void acquire() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (active >= maxActive) {
                slotReady.await();
            }
            active++;
        } finally {
            lock.unlock();
        }
    }

    private void release() {
        lock.lock();
        try {
            active--;
            slotReady.signalAll();
        } finally {
            lock.unlock();
        }
    }

    private void releaseAdmission() {
        lock.lock();
        try {
            admitted--;
        } finally {
            lock.unlock();
        }
    }

    private final class LimitedTask extends FutureTask<Void> {
        private final AtomicBoolean started = new AtomicBoolean();
        private final AtomicBoolean released = new AtomicBoolean();

        private LimitedTask(CompletableFuture<?> result, Runnable task) {
            super(() -> {
                boolean acquired = false;
                try {
                    acquire();
                    acquired = true;
                    task.run();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    result.completeExceptionally(e);
                } finally {
                    if (acquired) {
                        release();
                    }
                }
                return null;
            });
        }

        @Override
        public void run() {
            started.set(true);
            try {
                super.run();
            } finally {
                releaseOnce();
            }
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            boolean cancelled = super.cancel(mayInterruptIfRunning);
            if (cancelled && !started.get()) {
                releaseOnce();
            }
            return cancelled;
        }

        private void releaseOnce() {
            if (released.compareAndSet(false, true)) {
                releaseAdmission();
            }
        }
    }
}
