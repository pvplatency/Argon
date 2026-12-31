package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

public final class LoadPacer {
    public static final int PLAYER_BYPASS_RADIUS = 2;
    private static final int MAX_BYPASS_PER_TICK = 6;
    public static final long CALM_BUDGET_NS = 10_000_000L;
    public static final long MILD_BUDGET_NS = 7_500_000L;
    public static final long SEVERE_BUDGET_NS = 6_000_000L;
    public static final long CLIENT_CALM_BUDGET_NS = 7_000_000L;
    public static final long CLIENT_MILD_BUDGET_NS = 5_000_000L;
    public static final long CLIENT_SEVERE_BUDGET_NS = 3_000_000L;
    private static final long STARVATION_SLICE_NS = 2_000_000L;
    private static final long FALLBACK_TICK_WINDOW_NS = 50_000_000L;

    private static final class PendingPromotion<T> {
        final int cx;
        final int cz;
        final String dimKey;
        final Supplier<T> work;
        final CompletableFuture<T> future;

        PendingPromotion(int cx, int cz, String dimKey, Supplier<T> work, CompletableFuture<T> future) {
            this.cx = cx;
            this.cz = cz;
            this.dimKey = dimKey;
            this.work = work;
            this.future = future;
        }

        void run() {
            try {
                future.complete(work.get());
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        }
    }

    private static final class PacerQueue {
        final ConcurrentLinkedQueue<PendingPromotion<?>> ingress = new ConcurrentLinkedQueue<>();
        final ArrayList<PendingPromotion<?>> ready = new ArrayList<>(32);
        long tickStamp = Long.MIN_VALUE;
        long spentNs;
        int drainedThisTick;
        int bypassThisTick;
        int drainedLastTick = 1;
        volatile ServerLevel level;
        int[] pcx = new int[4];
        int[] pcz = new int[4];
        double[] hx = new double[4];
        double[] hz = new double[4];
        double[] bias = new double[4];
    }

    private static final ConcurrentHashMap<Executor, PacerQueue> QUEUES = new ConcurrentHashMap<>(4);
    private static final ConcurrentHashMap<ResourceKey<?>, String> DIM_KEYS = new ConcurrentHashMap<>(8);
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static final AtomicBoolean HOOKED = new AtomicBoolean();
    private static final ThreadLocal<double[]> HEADING = ThreadLocal.withInitial(() -> new double[3]);
    private static volatile boolean stopping;

    private LoadPacer() {
    }

    private static String dimKey(ServerLevel level) {
        if (level == null) {
            return null;
        }
        ResourceKey<?> key = level.dimension();
        String cached = DIM_KEYS.get(key);
        if (cached != null) {
            return cached;
        }
        String computed = key.identifier().toString();
        DIM_KEYS.putIfAbsent(key, computed);
        return computed;
    }

    public static boolean isLive() {
        return TickBudget.hasOnlinePlayers() || FrameGuard.get().hasActiveClientFrames();
    }

    public static boolean hasPending() {
        return PENDING.get() > 0;
    }

    public static long budgetNs(boolean live, double effTickMs, boolean pressured, FrameGuard.Level level) {
        if (!live) {
            return Long.MAX_VALUE;
        }
        boolean clientPaced = ChunkLoadConfig.clientPacing && FrameGuard.get().hasActiveClientFrames();
        if (level == FrameGuard.Level.SEVERE || effTickMs >= 38.0D) {
            return clientPaced ? CLIENT_SEVERE_BUDGET_NS : SEVERE_BUDGET_NS;
        }
        if (level == FrameGuard.Level.MILD || pressured || effTickMs >= 28.0D) {
            return clientPaced ? CLIENT_MILD_BUDGET_NS : MILD_BUDGET_NS;
        }
        return clientPaced ? CLIENT_CALM_BUDGET_NS : CALM_BUDGET_NS;
    }

    public static boolean shouldPace(ServerLevel level, int cx, int cz) {
        if (!isLive() || TickBudget.isInManagedBlock()) {
            return false;
        }
        if (level != null) {
            MinecraftServer srv = level.getServer();
            if (srv != null && !srv.isRunning()) {
                return false;
            }
        }
        return !nearAnyPlayer(dimKey(level), cx, cz);
    }

    public static <T> CompletableFuture<T> enqueue(
        ServerLevel level,
        int cx,
        int cz,
        Supplier<T> work,
        Executor mainExec
    ) {
        ensureHooked();
        if (stopping) {
            return CompletableFuture.supplyAsync(work, mainExec);
        }
        CompletableFuture<T> fut = new CompletableFuture<>();
        PacerQueue q = QUEUES.computeIfAbsent(mainExec, k -> new PacerQueue());
        if (level != null) {
            q.level = level;
        }
        PENDING.incrementAndGet();
        q.ingress.offer(new PendingPromotion<>(cx, cz, dimKey(level), work, fut));
        if (stopping) {
            mainExec.execute(() -> drainBudgeted(mainExec, Long.MAX_VALUE, true));
        }
        return fut;
    }

    public static boolean pollOne(Executor mainExec) {
        if (mainExec == null || PENDING.get() <= 0) {
            return false;
        }
        PacerQueue q = QUEUES.get(mainExec);
        if (q == null) {
            return false;
        }
        pullIngress(q);
        if (q.ready.isEmpty()) {
            return false;
        }
        ServerLevel level = q.level;
        MinecraftServer srv = level != null ? level.getServer() : null;
        long stamp = srv != null ? srv.getTickCount() : (System.nanoTime() / FALLBACK_TICK_WINDOW_NS);
        advanceWindow(q, stamp);

        boolean live = isLive();
        boolean srvStopping = srv != null && !srv.isRunning();
        FrameGuard gov = FrameGuard.get();
        long budget = budgetNs(live, TickBudget.lastRecordedTickMs(), gov.isServerTickPressured(), gov.level());
        return runBestIfAllowed(q, budget, !live || srvStopping || TickBudget.isInManagedBlock());
    }

    public static int drainBudgeted(Executor mainExec, long budgetNs, boolean forceBypass) {
        if (mainExec == null) {
            return 0;
        }
        PacerQueue q = QUEUES.get(mainExec);
        if (q == null) {
            return 0;
        }
        pullIngress(q);
        if (q.ready.isEmpty()) {
            return 0;
        }
        long start = System.nanoTime();
        int ran = 0;
        while (!q.ready.isEmpty()) {
            if (!forceBypass && ran > 0 && (System.nanoTime() - start) >= budgetNs) {
                break;
            }
            MoveTracker.PlayerMotion[] motions = activeMotionsFor(q);
            int idx = selectBest(q, motions);
            if (idx < 0) {
                break;
            }
            PendingPromotion<?> item = removeSwapLast(q.ready, idx);
            long t0 = System.nanoTime();
            decPending();
            item.run();
            q.spentNs += Math.max(0L, System.nanoTime() - t0);
            q.drainedThisTick++;
            ran++;
        }
        return ran;
    }

    public static void flushAll() {
        stopping = true;
        boolean drained;
        do {
            drained = false;
            for (PacerQueue q : QUEUES.values()) {
                pullIngress(q);
                while (!q.ready.isEmpty()) {
                    PendingPromotion<?> item = q.ready.remove(q.ready.size() - 1);
                    decPending();
                    item.run();
                    drained = true;
                }
            }
        } while (drained);
    }

    public static void resetSession() {
        flushAll();
        stopping = false;
        QUEUES.clear();
        PENDING.set(0);
    }

    private static void onTickStart(MinecraftServer srv) {
        if (PENDING.get() <= 0) {
            return;
        }
        boolean live = isLive();
        boolean srvStopping = srv != null && !srv.isRunning();
        long stamp = srv != null ? srv.getTickCount() : (System.nanoTime() / FALLBACK_TICK_WINDOW_NS);

        for (PacerQueue q : QUEUES.values()) {
            pullIngress(q);
            if (q.ready.isEmpty()) {
                continue;
            }
            advanceWindow(q, stamp);
            if (!live || srvStopping || TickBudget.isInManagedBlock()) {
                while (!q.ready.isEmpty()) {
                    PendingPromotion<?> item = q.ready.remove(q.ready.size() - 1);
                    decPending();
                    item.run();
                }
                continue;
            }
            if (q.drainedLastTick == 0) {
                long start = System.nanoTime();
                while (!q.ready.isEmpty()) {
                    if (!runBestIfAllowed(q, STARVATION_SLICE_NS, false)) {
                        break;
                    }
                    if (System.nanoTime() - start >= STARVATION_SLICE_NS) {
                        break;
                    }
                }
            } else {
                drainAdjacent(q);
            }
        }
    }

    private static void drainAdjacent(PacerQueue q) {
        MoveTracker.PlayerMotion[] motions = activeMotionsFor(q);
        if (motions.length == 0) {
            return;
        }
        long deadline = System.nanoTime() + 2_000_000L;
        int count = 0;
        for (int i = q.ready.size() - 1; i >= 0; i--) {
            PendingPromotion<?> item = q.ready.get(i);
            if (nearMotions(item.cx, item.cz, motions)) {
                boolean exact = false;
                for (MoveTracker.PlayerMotion m : motions) {
                    if (m != null && ((int) Math.floor(m.x) >> 4) == item.cx && ((int) Math.floor(m.z) >> 4) == item.cz) {
                        exact = true;
                        break;
                    }
                }
                if (!exact && count >= 4 && System.nanoTime() >= deadline) {
                    continue;
                }
                removeSwapLast(q.ready, i);
                long t0 = System.nanoTime();
                decPending();
                item.run();
                q.spentNs += Math.max(0L, System.nanoTime() - t0);
                q.drainedThisTick++;
                count++;
                i = Math.min(i, q.ready.size());
            }
        }
    }

    private static boolean runBestIfAllowed(PacerQueue q, long budgetNs, boolean forceBypass) {
        MoveTracker.PlayerMotion[] motions = activeMotionsFor(q);
        int bestIdx = selectBest(q, motions);
        if (bestIdx < 0) {
            return false;
        }
        PendingPromotion<?> best = q.ready.get(bestIdx);
        boolean near = !forceBypass && nearMotions(best.cx, best.cz, motions);
        boolean bypass = near && q.bypassThisTick < MAX_BYPASS_PER_TICK;
        if (!forceBypass && !bypass && q.drainedThisTick > 0) {
            if (q.spentNs >= budgetNs) {
                return false;
            }
            if (ChunkLoadConfig.clientPacing && FrameGuard.get().hasActiveClientFrames()) {
                FrameGuard gov = FrameGuard.get();
                boolean fast = false;
                boolean veryFast = false;
                for (MoveTracker.PlayerMotion m : motions) {
                    if (m != null) {
                        if (m.speedXZ >= 2.5D) {
                            veryFast = true;
                            fast = true;
                            break;
                        }
                        if (m.speedXZ >= 0.8D) {
                            fast = true;
                        }
                    }
                }
                int maxPerTick;
                if (gov.isInitialWorldLoadWindow() && !fast) {
                    maxPerTick = 14;
                } else if (gov.level() == FrameGuard.Level.SEVERE || TickBudget.lastRecordedTickMs() >= 38.0D) {
                    maxPerTick = veryFast ? 14 : 10;
                } else if (gov.level() == FrameGuard.Level.MILD || gov.isServerTickPressured() || gov.isInFrameHitch()) {
                    maxPerTick = veryFast ? 20 : 14;
                } else if (veryFast) {
                    maxPerTick = (gov.isRenderBusy() || gov.renderLoad() >= 0.60F) ? 22 : 32;
                } else if (fast) {
                    maxPerTick = (gov.isRenderBusy() || gov.renderLoad() >= 0.60F) ? 16 : 24;
                } else {
                    maxPerTick = 18;
                }
                if (q.drainedThisTick >= maxPerTick) {
                    return false;
                }
            }
        }
        removeSwapLast(q.ready, bestIdx);
        long t0 = System.nanoTime();
        decPending();
        best.run();
        q.spentNs += Math.max(0L, System.nanoTime() - t0);
        q.drainedThisTick++;
        if (bypass) {
            q.bypassThisTick++;
        }
        return true;
    }

    private static int selectBest(PacerQueue q, MoveTracker.PlayerMotion[] motions) {
        ArrayList<PendingPromotion<?>> list = q.ready;
        int n = list.size();
        if (n == 0) {
            return -1;
        }
        if (n == 1 || motions.length == 0) {
            return 0;
        }
        int mLen = motions.length;
        if (q.pcx.length < mLen) {
            q.pcx = new int[mLen];
            q.pcz = new int[mLen];
            q.hx = new double[mLen];
            q.hz = new double[mLen];
            q.bias = new double[mLen];
        }
        double[] params = HEADING.get();
        int valid = 0;
        for (MoveTracker.PlayerMotion m : motions) {
            if (m == null) {
                continue;
            }
            q.pcx[valid] = ((int) Math.floor(m.x)) >> 4;
            q.pcz[valid] = ((int) Math.floor(m.z)) >> 4;
            LookAhead.computeHeading(m.vx, m.vz, m.lookX, m.lookZ, params);
            q.hx[valid] = params[0];
            q.hz[valid] = params[1];
            q.bias[valid] = params[2];
            valid++;
        }
        if (valid == 0) {
            return 0;
        }
        int bestIdx = 0;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            PendingPromotion<?> item = list.get(i);
            double score = Double.POSITIVE_INFINITY;
            for (int j = 0; j < valid; j++) {
                double eff = LookAhead.effectiveDistanceWithHeading(
                    q.pcx[j], q.pcz[j], q.hx[j], q.hz[j], q.bias[j], item.cx, item.cz);
                if (eff < score) {
                    score = eff;
                }
            }
            if (score < bestScore) {
                bestScore = score;
                bestIdx = i;
                if (bestScore <= 0.0D) {
                    break;
                }
            }
        }
        return bestIdx;
    }

    private static MoveTracker.PlayerMotion[] activeMotionsFor(PacerQueue q) {
        MoveTracker tracker = ChunkEngine.get().moveTracker();
        ServerLevel level = q.level;
        if (level != null) {
            MoveTracker.PlayerMotion[] dm = tracker.getMotions(dimKey(level));
            if (dm.length > 0) {
                return dm;
            }
        } else if (!q.ready.isEmpty()) {
            String dk = q.ready.get(0).dimKey;
            if (dk != null) {
                MoveTracker.PlayerMotion[] dm = tracker.getMotions(dk);
                if (dm.length > 0) {
                    return dm;
                }
            }
        }
        return tracker.getAnyActiveMotions();
    }

    private static boolean nearAnyPlayer(String dk, int cx, int cz) {
        MoveTracker tracker = ChunkEngine.get().moveTracker();
        MoveTracker.PlayerMotion[] motions = dk != null ? tracker.getMotions(dk) : tracker.getAnyActiveMotions();
        if (motions.length == 0 && dk != null) {
            motions = tracker.getAnyActiveMotions();
        }
        return nearMotions(cx, cz, motions);
    }

    private static boolean nearMotions(int cx, int cz, MoveTracker.PlayerMotion[] motions) {
        for (MoveTracker.PlayerMotion m : motions) {
            if (m == null) {
                continue;
            }
            int pcx = ((int) Math.floor(m.x)) >> 4;
            int pcz = ((int) Math.floor(m.z)) >> 4;
            if (Math.abs(cx - pcx) <= PLAYER_BYPASS_RADIUS && Math.abs(cz - pcz) <= PLAYER_BYPASS_RADIUS) {
                return true;
            }
        }
        return false;
    }

    private static void pullIngress(PacerQueue q) {
        PendingPromotion<?> item;
        while ((item = q.ingress.poll()) != null) {
            q.ready.add(item);
        }
    }

    private static void advanceWindow(PacerQueue q, long stamp) {
        if (stamp != q.tickStamp) {
            q.drainedLastTick = q.tickStamp == Long.MIN_VALUE ? 1 : q.drainedThisTick;
            q.tickStamp = stamp;
            q.spentNs = 0L;
            q.drainedThisTick = 0;
            q.bypassThisTick = 0;
        }
    }

    private static PendingPromotion<?> removeSwapLast(ArrayList<PendingPromotion<?>> list, int idx) {
        int last = list.size() - 1;
        PendingPromotion<?> removed = list.get(idx);
        if (idx != last) {
            list.set(idx, list.get(last));
        }
        list.remove(last);
        return removed;
    }

    private static void decPending() {
        while (true) {
            int cur = PENDING.get();
            if (cur <= 0 || PENDING.compareAndSet(cur, cur - 1)) {
                return;
            }
        }
    }

    private static void ensureHooked() {
        if (!HOOKED.compareAndSet(false, true)) {
            return;
        }
        try {
            ServerTickEvents.START_SERVER_TICK.register(LoadPacer::onTickStart);
            ServerLifecycleEvents.SERVER_STOPPING.register(server -> flushAll());
        } catch (Throwable ignored) {
        }
    }
}
