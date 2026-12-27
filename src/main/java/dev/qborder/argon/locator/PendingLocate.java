package dev.qborder.argon.locator;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

final class PendingLocate<T> {
    private final Consumer<PendingLocate<T>> onRemove;
    private final CompletableFuture<T> shared = new CompletableFuture<>();
    private StructureLocator.SearchHandle<T> handle;
    private int subscribers;
    private boolean closed;

    PendingLocate(Consumer<PendingLocate<T>> onRemove) {
        this.onRemove = onRemove;
    }

    synchronized CompletableFuture<T> subscribe() {
        if (closed) {
            return null;
        }
        subscribers++;
        CompletableFuture<T> child = shared.copy();
        child.whenComplete((ignoredResult, ignoredError) -> unsubscribe());
        return child;
    }

    synchronized void attach(StructureLocator.SearchHandle<T> task) {
        this.handle = task;
        if (closed) {
            task.cancel();
            return;
        }
        task.future().whenComplete(this::finish);
    }

    void fail(Throwable error) {
        finish(null, error);
    }

    void shutdown() {
        StructureLocator.SearchHandle<T> toCancel;
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            toCancel = handle;
        }
        if (toCancel != null) {
            toCancel.cancel();
        }
        shared.completeExceptionally(new RejectedExecutionException("locator stopped"));
    }

    private void finish(T value, Throwable error) {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            onRemove.accept(this);
        }
        if (error == null) {
            shared.complete(value);
        } else {
            shared.completeExceptionally(error);
        }
    }

    private void unsubscribe() {
        StructureLocator.SearchHandle<T> toCancel = null;
        boolean abandoned = false;
        synchronized (this) {
            subscribers--;
            if (subscribers == 0 && !closed) {
                closed = true;
                onRemove.accept(this);
                toCancel = handle;
                abandoned = true;
            }
        }
        if (toCancel != null) {
            toCancel.cancel();
        }
        if (abandoned) {
            shared.cancel(false);
        }
    }
}
