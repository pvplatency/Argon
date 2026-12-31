package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import net.minecraft.world.level.ChunkPos;

public final class TaskQueue {
    private static final int BUCKETS_COUNT = 64;
    public static final long NO_URGENT = Long.MIN_VALUE;

    @SuppressWarnings("unchecked")
    private static final ConcurrentLinkedQueue<Task<?>>[] BUCKETS = new ConcurrentLinkedQueue[BUCKETS_COUNT];
    private static final AtomicLong NON_EMPTY = new AtomicLong();
    private static final AtomicInteger IN_FLIGHT = new AtomicInteger();
    private static final AtomicInteger QUEUED = new AtomicInteger();
    private static final AtomicInteger PUMP_WIP = new AtomicInteger();
    private static final AtomicBoolean REBALANCING = new AtomicBoolean();
    private static volatile boolean urgentRebalance;

    private static final ArrayList<Task<?>> STAY = new ArrayList<>(64);
    private static final ArrayList<Task<?>> MOVED = new ArrayList<>(128);
    private static int[] movedTargets = new int[128];

    private static volatile int anchorX = Integer.MIN_VALUE;
    private static volatile int anchorZ = Integer.MIN_VALUE;
    private static volatile int lastCx = Integer.MIN_VALUE;
    private static volatile int lastCz = Integer.MIN_VALUE;
    private static volatile int lastDir = Integer.MIN_VALUE;
    private static volatile long lastRebalanceNs;

    private static final Object URGENT_LOCK = new Object();
    private static final long[] URGENT_STACK = new long[16];
    private static int urgentTop;
    private static final AtomicInteger URGENT_DEPTH = new AtomicInteger();
    private static final AtomicInteger BLOCK_WAITERS = new AtomicInteger();
    private static final AtomicLong PENDING_URGENT = new AtomicLong(NO_URGENT);
    private static volatile long urgentPacked = NO_URGENT;

    static {
        for (int i = 0; i < BUCKETS_COUNT; i++) {
            BUCKETS[i] = new ConcurrentLinkedQueue<>();
        }
    }

    private TaskQueue() {
    }

    private static final class Task<T> implements Runnable {
        final int cx;
        final int cz;
        final int statusRank;
        final Supplier<T> work;
        final Supplier<CompletableFuture<T>> asyncWork;
        final CompletableFuture<T> future;
        Executor pool;

        Task(int cx, int cz, int statusRank, Supplier<T> work, Supplier<CompletableFuture<T>> asyncWork, CompletableFuture<T> future) {
            this.cx = cx;
            this.cz = cz;
            this.statusRank = statusRank;
            this.work = work;
            this.asyncWork = asyncWork;
            this.future = future;
        }

        @Override
        public void run() {
            Executor exec = this.pool;
            this.pool = null;
            if (this.asyncWork != null) {
                CompletableFuture<T> inner = null;
                Throwable err = null;
                try {
                    inner = this.asyncWork.get();
                } catch (Throwable t) {
                    err = t;
                } finally {
                    IN_FLIGHT.decrementAndGet();
                    if (FrameGuard.get().hasActiveClientFrames()) {
                        WorkerPool.recordCurrentAlloc();
                    }
                }
                if (err != null) {
                    future.completeExceptionally(err);
                } else if (inner == null) {
                    future.complete(null);
                } else if (inner.isDone()) {
                    completeFromDone(inner, future);
                } else {
                    inner.whenComplete((r, e) -> {
                        if (e != null) {
                            future.completeExceptionally(e);
                        } else {
                            future.complete(r);
                        }
                    });
                }
                afterRun(exec);
                return;
            }
            T res = null;
            Throwable err = null;
            try {
                res = this.work.get();
            } catch (Throwable t) {
                err = t;
            } finally {
                IN_FLIGHT.decrementAndGet();
                if (FrameGuard.get().hasActiveClientFrames()) {
                    WorkerPool.recordCurrentAlloc();
                }
            }
            if (err != null) {
                future.completeExceptionally(err);
            } else {
                future.complete(res);
            }
            afterRun(exec);
        }

        private static void afterRun(Executor exec) {
            if (exec == null) {
                return;
            }
            if (NON_EMPTY.get() != 0L) {
                pump(exec);
            } else if (ChunkEngine.get().areaLock().activeCount() < ChunkLoadConfig.activeWorkers) {
                ChunkEngine.get().areaLock().pumpPending();
            }
        }
    }

    private static <T> void completeFromDone(CompletableFuture<T> inner, CompletableFuture<T> outer) {
        try {
            outer.complete(inner.join());
        } catch (java.util.concurrent.CompletionException ce) {
            outer.completeExceptionally(ce.getCause() != null ? ce.getCause() : ce);
        } catch (Throwable t) {
            outer.completeExceptionally(t);
        }
    }

    public static boolean hasQueued() {
        return NON_EMPTY.get() != 0L && QUEUED.get() > 0;
    }

    public static int inFlightCount() {
        return IN_FLIGHT.get();
    }

    public static boolean hasUrgent() {
        return URGENT_DEPTH.get() > 0 && urgentPacked != NO_URGENT;
    }

    public static long urgentPacked() {
        return URGENT_DEPTH.get() > 0 ? urgentPacked : NO_URGENT;
    }

    public static boolean isServerBlocked() {
        return BLOCK_WAITERS.get() > 0;
    }

    public static void enterBlockWait() {
        BLOCK_WAITERS.incrementAndGet();
    }

    public static void exitBlockWait() {
        BLOCK_WAITERS.updateAndGet(v -> v > 0 ? v - 1 : 0);
    }

    public static void recordSyncCandidate(int cx, int cz) {
        PENDING_URGENT.set(ChunkPos.pack(cx, cz));
    }

    public static boolean enterUrgentBlock() {
        long packed = PENDING_URGENT.getAndSet(NO_URGENT);
        if (packed == NO_URGENT) {
            return false;
        }
        synchronized (URGENT_LOCK) {
            if (urgentTop < URGENT_STACK.length) {
                URGENT_STACK[urgentTop] = packed;
            }
            urgentTop++;
            urgentPacked = packed;
            URGENT_DEPTH.set(urgentTop);
        }
        try {
            if (QUEUED.get() > 4) {
                triggerRebalance(true);
            }
            wakeIfQueued();
            ChunkEngine.get().workerPool().executor().execute(() -> ChunkEngine.get().areaLock().pumpPending());
            FrameGuard.get().wakeDispatchers();
        } catch (Throwable ignored) {
        }
        return true;
    }

    public static void exitUrgentBlock() {
        synchronized (URGENT_LOCK) {
            if (urgentTop > 0) {
                urgentTop--;
            }
            if (urgentTop <= 0) {
                urgentTop = 0;
                URGENT_DEPTH.set(0);
                PENDING_URGENT.set(NO_URGENT);
                urgentPacked = NO_URGENT;
            } else {
                urgentPacked = URGENT_STACK[Math.min(urgentTop - 1, URGENT_STACK.length - 1)];
                URGENT_DEPTH.set(urgentTop);
            }
        }
    }

    public static int reservedUpstreamWorkers(int workers) {
        if (workers <= 1) {
            return 0;
        }
        if (workers <= 7) {
            return 1;
        }
        if (workers <= 16) {
            return 2;
        }
        return Math.max(2, workers / 8);
    }

    public static void resetSession() {
        anchorX = Integer.MIN_VALUE;
        anchorZ = Integer.MIN_VALUE;
        lastCx = Integer.MIN_VALUE;
        lastCz = Integer.MIN_VALUE;
        lastDir = Integer.MIN_VALUE;
        lastRebalanceNs = 0L;
        synchronized (URGENT_LOCK) {
            urgentTop = 0;
            URGENT_DEPTH.set(0);
            BLOCK_WAITERS.set(0);
            PENDING_URGENT.set(NO_URGENT);
            urgentPacked = NO_URGENT;
            urgentRebalance = false;
        }
    }

    private static void setBit(int idx) {
        long bit = 1L << idx;
        while (true) {
            long cur = NON_EMPTY.get();
            if ((cur & bit) != 0L || NON_EMPTY.compareAndSet(cur, cur | bit)) {
                return;
            }
        }
    }

    private static void clearBitIfEmpty(int idx, ConcurrentLinkedQueue<Task<?>> q) {
        long bit = 1L << idx;
        while (true) {
            long cur = NON_EMPTY.get();
            long next = cur & ~bit;
            if (cur == next || NON_EMPTY.compareAndSet(cur, next)) {
                break;
            }
        }
        if (!q.isEmpty()) {
            setBit(idx);
        }
    }

    public static int computeBucket(int cx, int cz, int statusRank, MoveTracker.PlayerMotion[] motions) {
        long up = urgentPacked();
        boolean urgent = up != NO_URGENT;
        if (urgent) {
            int ux = ChunkPos.getX(up);
            int uz = ChunkPos.getZ(up);
            long cheb = Math.max(Math.abs((long) cx - ux), Math.abs((long) cz - uz));
            if (cheb == 0L) {
                return 0;
            }
            if (cheb == 1L) {
                return 1;
            }
            if (cheb <= 3L) {
                return Math.min(5, 2 + Math.max(0, (7 - statusRank) / 2));
            }
            if (cheb <= 8L) {
                return Math.min(11, 6 + Math.max(0, (7 - statusRank) / 2));
            }
        }
        double bestEff = 63.0D;
        if (motions == null || motions.length == 0) {
            int ax = anchorX;
            int az = anchorZ;
            if (ax == Integer.MIN_VALUE || Math.abs((long) cx - ax) > 128L || Math.abs((long) cz - az) > 128L) {
                anchorX = ax = cx;
                anchorZ = az = cz;
            }
            bestEff = Math.min(63L, Math.max(Math.abs((long) cx - ax), Math.abs((long) cz - az)));
        } else {
            for (MoveTracker.PlayerMotion m : motions) {
                if (m == null) {
                    continue;
                }
                int pcx = ((int) Math.floor(m.x)) >> 4;
                int pcz = ((int) Math.floor(m.z)) >> 4;
                long dx = (long) cx - pcx;
                long dz = (long) cz - pcz;
                if (dx * dx + dz * dz > 16384L) {
                    continue;
                }
                double eff = LookAhead.effectiveDistance(pcx, pcz, m.vx, m.vz, m.lookX, m.lookZ, cx, cz);
                if (eff < bestEff) {
                    bestEff = eff;
                }
            }
        }
        int ring = bestEff <= 24.0D
            ? Math.max(0, (int) Math.round(bestEff * 2.0D))
            : Math.min(55, 48 + (int) Math.round((bestEff - 24.0D) * 0.175D));
        int bucket = ring + Math.max(0, 7 - statusRank);
        if (urgent) {
            return Math.clamp(bucket + 12, 12, BUCKETS_COUNT - 1);
        }
        return Math.clamp(bucket, 0, BUCKETS_COUNT - 1);
    }

    public static void onMotionsUpdated(MoveTracker.PlayerMotion[] motions) {
        if (motions == null || motions.length == 0 || NON_EMPTY.get() == 0L || QUEUED.get() < 8) {
            return;
        }
        MoveTracker.PlayerMotion p = motions[0];
        if (p == null) {
            return;
        }
        long now = System.nanoTime();
        long debounce = p.speedXZ >= 2.5D ? 200_000_000L : 400_000_000L;
        if (lastCx != Integer.MIN_VALUE && (now - lastRebalanceNs) < debounce) {
            return;
        }
        int pcx = ((int) Math.floor(p.x)) >> 4;
        int pcz = ((int) Math.floor(p.z)) >> 4;
        int look = (((int) Math.round(p.lookX * 3.0D)) << 8) ^ ((int) Math.round(p.lookZ * 3.0D) & 0xFF);
        int vel = p.speedXZ >= LookAhead.HIGH_SPEED_THRESHOLD
            ? ((((int) Math.round(p.dirX * 4.0D)) << 4) ^ ((int) Math.round(p.dirZ * 4.0D) & 0xF))
            : 0;
        int dir = (look << 12) ^ vel;
        if (pcx == lastCx && pcz == lastCz && dir == lastDir) {
            return;
        }
        if (lastCx != Integer.MIN_VALUE && dir == lastDir && Math.abs(pcx - lastCx) < 2 && Math.abs(pcz - lastCz) < 2) {
            return;
        }
        lastCx = pcx;
        lastCz = pcz;
        lastDir = dir;
        lastRebalanceNs = now;
        triggerRebalance(false);
    }

    private static void triggerRebalance(boolean urgent) {
        if (!REBALANCING.compareAndSet(false, true)) {
            if (urgent) {
                urgentRebalance = true;
            }
            return;
        }
        try {
            ChunkEngine.get().workerPool().executor().execute(() -> {
                try {
                    rebalance();
                } finally {
                    REBALANCING.set(false);
                    while (urgentRebalance && REBALANCING.compareAndSet(false, true)) {
                        urgentRebalance = false;
                        try {
                            rebalance();
                        } finally {
                            REBALANCING.set(false);
                        }
                    }
                }
            });
        } catch (Throwable ignored) {
            REBALANCING.set(false);
        }
    }

    private static void rebalance() {
        int movedCount = 0;
        long touched = 0L;
        STAY.clear();
        MOVED.clear();
        MoveTracker.PlayerMotion[] motions = ChunkEngine.get().moveTracker().getAnyActiveMotions();
        try {
            int perBucket = Math.clamp(QUEUED.get() + 32, 32, 512);
            long mask = NON_EMPTY.get();
            while (mask != 0L) {
                int b = Long.numberOfTrailingZeros(mask);
                mask &= mask - 1L;
                ConcurrentLinkedQueue<Task<?>> q = BUCKETS[b];
                STAY.clear();
                for (int i = 0; i < perBucket; i++) {
                    Task<?> t = q.poll();
                    if (t == null) {
                        break;
                    }
                    int target = computeBucket(t.cx, t.cz, t.statusRank, motions);
                    if (target == b) {
                        STAY.add(t);
                    } else {
                        if (movedCount == movedTargets.length) {
                            movedTargets = Arrays.copyOf(movedTargets, movedTargets.length << 1);
                        }
                        MOVED.add(t);
                        movedTargets[movedCount++] = target;
                    }
                }
                if (!STAY.isEmpty()) {
                    for (int i = 0, n = STAY.size(); i < n; i++) {
                        q.offer(STAY.get(i));
                    }
                    STAY.clear();
                    setBit(b);
                } else {
                    touched |= 1L << b;
                }
            }
            for (int i = 0; i < movedCount; i++) {
                int target = movedTargets[i];
                BUCKETS[target].offer(MOVED.get(i));
                setBit(target);
            }
            movedCount = 0;
            MOVED.clear();
            while (touched != 0L) {
                int b = Long.numberOfTrailingZeros(touched);
                touched &= touched - 1L;
                ConcurrentLinkedQueue<Task<?>> q = BUCKETS[b];
                if (q.isEmpty()) {
                    clearBitIfEmpty(b, q);
                }
            }
        } finally {
            for (int i = 0, n = STAY.size(); i < n; i++) {
                Task<?> t = STAY.get(i);
                int target = computeBucket(t.cx, t.cz, t.statusRank, motions);
                BUCKETS[target].offer(t);
                setBit(target);
            }
            for (int i = 0; i < movedCount; i++) {
                int target = movedTargets[i];
                BUCKETS[target].offer(MOVED.get(i));
                setBit(target);
            }
            STAY.clear();
            MOVED.clear();
            if (movedTargets.length > 4096) {
                movedTargets = new int[256];
            }
            if (NON_EMPTY.get() != 0L) {
                pump(ChunkEngine.get().workerPool().executor());
            }
        }
    }

    public static <T> CompletableFuture<T> submit(int cx, int cz, int statusRank, Supplier<T> work, Executor pool) {
        return submitInternal(cx, cz, statusRank, work, null, pool);
    }

    public static <T> CompletableFuture<T> submitFuture(int cx, int cz, int statusRank, Supplier<CompletableFuture<T>> asyncWork, Executor pool) {
        return submitInternal(cx, cz, statusRank, null, asyncWork, pool);
    }

    private static <T> CompletableFuture<T> submitInternal(
        int cx, int cz, int statusRank,
        Supplier<T> work, Supplier<CompletableFuture<T>> asyncWork,
        Executor pool
    ) {
        MoveTracker.PlayerMotion[] motions = ChunkEngine.get().moveTracker().getAnyActiveMotions();
        boolean headless = motions.length == 0;
        if (NON_EMPTY.get() == 0L) {
            int cur = IN_FLIGHT.get();
            if (cur < effectiveCap() && IN_FLIGHT.compareAndSet(cur, cur + 1)) {
                CompletableFuture<T> fut = new CompletableFuture<>();
                Task<T> t = new Task<>(cx, cz, statusRank, work, asyncWork, fut);
                t.pool = pool;
                try {
                    pool.execute(t);
                } catch (Throwable err) {
                    t.pool = null;
                    IN_FLIGHT.decrementAndGet();
                    fut.completeExceptionally(err);
                }
                return fut;
            }
        }
        int bucket = (headless && !hasUrgent())
            ? Math.clamp(7 - statusRank, 0, BUCKETS_COUNT - 1)
            : computeBucket(cx, cz, statusRank, motions);
        CompletableFuture<T> fut = new CompletableFuture<>();
        QUEUED.incrementAndGet();
        BUCKETS[bucket].offer(new Task<>(cx, cz, statusRank, work, asyncWork, fut));
        setBit(bucket);
        pump(pool);
        return fut;
    }

    public static void wakeIfQueued() {
        if (hasQueued()) {
            pump(ChunkEngine.get().workerPool().executor());
        }
    }

    public static void onAreaReleased(Executor pool) {
        if (pool != null && hasQueued()) {
            pump(pool);
        }
    }

    private static int effectiveCap() {
        int workers = Math.max(1, ChunkLoadConfig.activeWorkers);
        if (hasUrgent() || isServerBlocked()) {
            return workers;
        }
        int activeAreas = ChunkEngine.get().areaLock().activeCount();
        FrameGuard gov = FrameGuard.get();
        int govCap = gov.inFlightCap(workers);
        if (activeAreas == 0) {
            if (!gov.hasActiveClientFrames() && !TickBudget.hasOnlinePlayers() && workers <= 2) {
                return Math.max(govCap, workers + 2);
            }
            return govCap;
        }
        if (govCap < workers) {
            return Math.max(1, govCap - activeAreas);
        }
        int reserved = Math.max(1, reservedUpstreamWorkers(workers));
        if (!gov.hasActiveClientFrames() && !TickBudget.hasOnlinePlayers()) {
            return Math.max(reserved, workers - activeAreas + Math.max(4, workers / 2));
        }
        int cap = Math.max(reserved + 1, workers - activeAreas + Math.max(2, reserved + 1));
        return gov.level() == FrameGuard.Level.SEVERE ? Math.min(govCap, cap) : Math.max(cap, govCap - activeAreas);
    }

    private static Task<?> pollHighest() {
        while (true) {
            long mask = NON_EMPTY.get();
            if (mask == 0L) {
                return null;
            }
            int idx = Long.numberOfTrailingZeros(mask);
            ConcurrentLinkedQueue<Task<?>> q = BUCKETS[idx];
            Task<?> t = q.poll();
            if (t != null) {
                QUEUED.decrementAndGet();
                if (q.isEmpty()) {
                    clearBitIfEmpty(idx, q);
                }
                return t;
            }
            clearBitIfEmpty(idx, q);
        }
    }

    private static void pump(Executor pool) {
        if (NON_EMPTY.get() == 0L || IN_FLIGHT.get() >= effectiveCap()) {
            return;
        }
        if (PUMP_WIP.getAndIncrement() != 0) {
            return;
        }
        try {
            do {
                while (true) {
                    int cap = effectiveCap();
                    int cur = IN_FLIGHT.get();
                    if (cur >= cap) {
                        break;
                    }
                    if (!IN_FLIGHT.compareAndSet(cur, cur + 1)) {
                        continue;
                    }
                    Task<?> next = pollHighest();
                    if (next == null) {
                        IN_FLIGHT.decrementAndGet();
                        ChunkEngine.get().areaLock().pumpPending();
                        break;
                    }
                    next.pool = pool;
                    try {
                        pool.execute(next);
                    } catch (Throwable err) {
                        next.pool = null;
                        IN_FLIGHT.decrementAndGet();
                        next.future.completeExceptionally(err);
                    }
                }
            } while (PUMP_WIP.decrementAndGet() > 0);
        } catch (Throwable t) {
            PUMP_WIP.set(0);
            throw t;
        }
    }
}
