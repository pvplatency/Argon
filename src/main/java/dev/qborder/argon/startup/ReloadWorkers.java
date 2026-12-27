package dev.qborder.argon.startup;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import dev.qborder.argon.cfg.ArgonLog;

public final class ReloadWorkers {
    private static final AtomicInteger THREAD_ID = new AtomicInteger(1);
    private static volatile ExecutorService reloadPool;

    private ReloadWorkers() {
    }

    public static ExecutorService getPool() {
        ExecutorService pool = reloadPool;
        if (pool == null || pool.isShutdown()) {
            synchronized (ReloadWorkers.class) {
                pool = reloadPool;
                if (pool == null || pool.isShutdown()) {
                    int cores = Runtime.getRuntime().availableProcessors();
                    int workers = Math.max(2, Math.min(cores, 16));
                    pool = Executors.newFixedThreadPool(workers, task -> {
                        Thread thread = new Thread(task, "Argon-Reload-" + THREAD_ID.getAndIncrement());
                        thread.setDaemon(true);
                        thread.setPriority(Math.min(Thread.NORM_PRIORITY + 1, Thread.MAX_PRIORITY));
                        return thread;
                    });
                    reloadPool = pool;
                    ArgonLog.info("reload pool ready ({} workers)", workers);
                }
            }
        }
        return pool;
    }

    public static void shutdown() {
        ExecutorService pool = reloadPool;
        if (pool != null) {
            pool.shutdownNow();
            reloadPool = null;
        }
    }
}
