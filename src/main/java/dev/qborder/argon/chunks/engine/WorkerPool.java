package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

public final class WorkerPool implements AutoCloseable {
    private static final long[] EMPTY_IDS = new long[0];

    public static int workerPriority(boolean clientEnv) {
        return clientEnv ? ThreadHints.clientWorkerJavaPriority() : Thread.NORM_PRIORITY;
    }

    private static final class ArgonWorkerThread extends ForkJoinWorkerThread {
        final WorkerPool owner;
        final int slotIdx;
        final int parallelism;
        long lastAllocBytes = -1L;

        ArgonWorkerThread(ForkJoinPool pool, WorkerPool owner, int idx, int slotIdx, int parallelism) {
            super(pool);
            this.owner = owner;
            this.slotIdx = slotIdx;
            this.parallelism = parallelism;
            setName("argon-chunk-" + idx);
            setPriority(workerPriority(ChunkLoadConfig.isClientEnv()));
            setDaemon(true);
        }

        @Override
        protected void onStart() {
            super.onStart();
            owner.registerThread(threadId());
            this.lastAllocBytes = FrameGuard.currentThreadAllocBytes();
            ThreadHints.applyWorkerAffinity(this.slotIdx, this.parallelism);
        }

        @Override
        protected void onTermination(Throwable ex) {
            owner.unregisterThread(threadId());
            super.onTermination(ex);
        }
    }

    public static void recordCurrentAlloc() {
        if (!(Thread.currentThread() instanceof ArgonWorkerThread wt)) {
            return;
        }
        long now = FrameGuard.currentThreadAllocBytes();
        if (now < 0L) {
            return;
        }
        long prev = wt.lastAllocBytes;
        wt.lastAllocBytes = now;
        if (prev >= 0L && now > prev) {
            FrameGuard.get().addWorkerAllocBytes(now - prev);
        }
    }

    private volatile ForkJoinPool pool;
    private volatile int workers;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile int maxDispatches;
    private final LongAdder submitted = new LongAdder();
    private final LongAdder completed = new LongAdder();
    private final AtomicInteger threadSeq = new AtomicInteger(1);
    private final Set<Long> liveIds = ConcurrentHashMap.newKeySet();
    private volatile long[] idSnapshot = EMPTY_IDS;

    private final Executor exec = cmd -> {
        ForkJoinPool target = this.pool;
        if (this.closed.get() || target == null || target.isShutdown()) {
            cmd.run();
            return;
        }
        submitted.increment();
        try {
            target.execute(() -> {
                try {
                    cmd.run();
                } finally {
                    completed.increment();
                }
            });
        } catch (RejectedExecutionException ignored) {
            cmd.run();
            completed.increment();
        }
    };

    private final Executor inlineExec = cmd -> {
        if (this.closed.get() || (Thread.currentThread() instanceof ArgonWorkerThread wt && wt.owner == this)) {
            cmd.run();
            return;
        }
        this.exec.execute(cmd);
    };

    public WorkerPool() {
        this(ChunkLoadConfig.activeWorkers, ChunkLoadConfig.effectiveMaxConcurrentDispatches());
    }

    public WorkerPool(int parallelism, int maxDispatches) {
        this.workers = Math.clamp(parallelism, 1, 256);
        this.maxDispatches = Math.max(this.workers * 3, maxDispatches);
        this.pool = createPool(this.workers);
    }

    private ForkJoinPool createPool(int targetWorkers) {
        int threads = Math.clamp(targetWorkers, 1, 256);
        AtomicInteger slotSeq = new AtomicInteger(0);
        ForkJoinPool.ForkJoinWorkerThreadFactory factory = fjp -> {
            int slot = Math.floorMod(slotSeq.getAndIncrement(), threads);
            return new ArgonWorkerThread(fjp, this, threadSeq.getAndIncrement(), slot, threads);
        };
        int maxSize = Math.min(256, threads + Math.max(2, Math.min(8, threads / 2)));
        return new ForkJoinPool(
            threads,
            factory,
            null,
            true,
            threads,
            maxSize,
            1,
            p -> p.getPoolSize() >= maxSize,
            60L,
            TimeUnit.SECONDS
        );
    }

    public synchronized void setParallelism(int nextParallelism) {
        int clamped = Math.clamp(nextParallelism, 1, 256);
        ChunkLoadConfig.activeWorkers = clamped;
        if (closed.get() || clamped == this.workers) {
            return;
        }
        ForkJoinPool prev = this.pool;
        this.workers = clamped;
        this.maxDispatches = Math.max(clamped * 3, ChunkLoadConfig.effectiveMaxConcurrentDispatches());
        this.pool = createPool(clamped);
        FrameGuard.get().updateMaxWorkers(clamped);
        if (prev != null) {
            prev.shutdown();
        }
    }

    public Executor executor() {
        return exec;
    }

    public Executor inlineIfWorker() {
        return inlineExec;
    }

    public int parallelism() {
        return workers;
    }

    public int maxConcurrentDispatches() {
        return maxDispatches;
    }

    public long submitted() {
        return submitted.sum();
    }

    public long completed() {
        return completed.sum();
    }

    public long queueDepth() {
        ForkJoinPool p = this.pool;
        return p == null ? 0L : p.getQueuedSubmissionCount() + p.getQueuedTaskCount();
    }

    public long[] activeThreadIds() {
        return idSnapshot;
    }

    private void registerThread(long id) {
        liveIds.add(id);
        rebuildSnapshot();
    }

    private void unregisterThread(long id) {
        liveIds.remove(id);
        rebuildSnapshot();
    }

    private synchronized void rebuildSnapshot() {
        int sz = liveIds.size();
        if (sz == 0) {
            idSnapshot = EMPTY_IDS;
            return;
        }
        long[] ids = new long[sz];
        int i = 0;
        for (Long id : liveIds) {
            if (i == ids.length) {
                ids = Arrays.copyOf(ids, ids.length + 4);
            }
            ids[i++] = id;
        }
        idSnapshot = i == ids.length ? ids : Arrays.copyOf(ids, i);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            ForkJoinPool p = this.pool;
            if (p != null) {
                p.shutdown();
            }
        }
    }
}
