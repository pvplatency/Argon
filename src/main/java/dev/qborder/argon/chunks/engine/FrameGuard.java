package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;

public final class FrameGuard {
    public enum Level { CALM, MILD, SEVERE }

    private static final FrameGuard INSTANCE = new FrameGuard();

    static final long INTERVAL_MS = 100L;
    static final float MIN_SEND_RATE = 6.0F;
    static final float LIVE_MIN_SEND_RATE = 24.0F;
    static final float MAX_LOCAL_SEND_RATE = 64.0F;
    static final float MAX_REMOTE_SEND_RATE = 48.0F;

    static final double TICK_MILD_MS = 35.0D;
    static final double TICK_SEVERE_MS = 44.0D;
    static final double TICK_CALM_EXIT_MS = 29.0D;
    static final double TICK_SEVERE_EXIT_MS = 37.0D;
    static final double SPIKE_MILD = 0.04D;
    static final double SPIKE_SEVERE = 0.12D;
    static final double GC_MILD = 0.06D;
    static final double GC_SEVERE = 0.20D;
    static final double ALLOC_MILD_MB_S =
        computeAllocMildThreshold(Runtime.getRuntime().maxMemory() / (1024L * 1024L));
    static final double ALLOC_SEVERE_MB_S = ALLOC_MILD_MB_S * 1.8D;

    private static final long FRAME_STALE_NS = 1_500_000_000L;
    private static final double WINDOW_MS = 10_000.0D;
    static final double HEAP_HEADROOM_MILD = 0.28D;
    static final double HEAP_HEADROOM_SEVERE = 0.18D;
    static final double CONCURRENT_GC_HEADROOM_MILD = 0.16D;
    static final double CONCURRENT_GC_HEADROOM_SEVERE = 0.10D;
    static final double CONCURRENT_GC_ALLOC_MULT = 1.30D;
    static final boolean CONCURRENT_LOW_PAUSE_GC = detectConcurrentGc();
    private static final int INITIAL_CALM_STREAK_TARGET = 35;
    private static final long INITIAL_LOAD_MIN_NS = 3_000_000_000L;
    private static final long INITIAL_LOAD_MAX_NS = 9_000_000_000L;
    private static final com.sun.management.ThreadMXBean THREAD_ALLOC_BEAN = resolveThreadAllocBean();
    private static final MemoryPoolMXBean OLD_GEN_POOL = resolveOldGenPool();

    private final CopyOnWriteArrayList<WeakReference<Runnable>> wakeupListeners = new CopyOnWriteArrayList<>();

    private volatile long lastFrameNs;
    private volatile long renderedFrames;
    private volatile double lastFrameDtMs = 16.7D;
    private volatile boolean initialLoadPending;
    private volatile long initialLoadFirstFrameNs;
    private volatile long initialLoadMinUntilNs;
    private volatile long initialLoadUntilNs;
    private volatile int initialCalmStreak;
    private volatile int hitchCooldownFrames;
    private volatile long hitchCooldownUntilNs;
    private volatile double frameEwmaMs = 16.7D;
    private volatile double baselineMs = 16.7D;
    private volatile double spikeRate;
    private volatile int frameResetGen;
    private int observedFrameResetGen;
    private double windowAccumMs;
    private double windowMinMs = Double.POSITIVE_INFINITY;
    private double prevWindowMinMs = Double.POSITIVE_INFINITY;
    private int warmupFrames;

    private volatile double serverTickMs;
    private volatile double serverTickEwmaMs;
    private volatile double serverTickPeakMs;
    private volatile int serverHitchTicks;
    private int lastBrakedTick = -1;
    private volatile int clientWorldSections = 24;
    private volatile boolean renderBusy;
    private volatile float renderLoad;
    private volatile int packetQueueSize;
    private volatile int lightQueueSize;

    private volatile float sendRate = MAX_LOCAL_SEND_RATE;
    private volatile Level effective = Level.CALM;
    private volatile int targetWorkers;
    private final AtomicInteger clientElasticCap = new AtomicInteger();
    private volatile double heapFreeHeadroom = 1.0D;
    private final LongAdder workerAllocBytes = new LongAdder();
    private long lastClientAllocWallNs;

    private int maxWorkers;
    private float minSendRateFloor = MIN_SEND_RATE;
    private volatile int calmIntervals;
    private int mildIntervals;
    private long lastGcPauseMs;
    private volatile long lastGcWallNs;
    private volatile long lastGcSpikeHoldUntilNs;
    private volatile double lastGcFraction;
    private volatile double allocRateMbPerSec;
    private volatile double allocEwmaMbPerSec;
    private long[] lastAllocThreadIds;
    private long lastAllocTotalBytes = -1L;
    private long lastAllocWallNs;
    private volatile boolean integratedGpu;
    private volatile boolean running;
    private ScheduledExecutorService executor;
    private Consumer<String> log;
    private long lastLogNs;
    private volatile GarbageCollectorMXBean[] gcBeans = new GarbageCollectorMXBean[0];
    private final Object lock = new Object();

    private FrameGuard() {
    }

    public static FrameGuard get() {
        return INSTANCE;
    }

    private static boolean detectConcurrentGc() {
        try {
            for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
                String name = bean.getName().toLowerCase(Locale.ROOT);
                if (name.contains("zgc") || name.contains("shenandoah")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static double effectiveHeadroomMild() {
        return CONCURRENT_LOW_PAUSE_GC ? CONCURRENT_GC_HEADROOM_MILD : HEAP_HEADROOM_MILD;
    }

    public static double effectiveHeadroomSevere() {
        return CONCURRENT_LOW_PAUSE_GC ? CONCURRENT_GC_HEADROOM_SEVERE : HEAP_HEADROOM_SEVERE;
    }

    public static double effectiveAllocMild() {
        return CONCURRENT_LOW_PAUSE_GC ? ALLOC_MILD_MB_S * CONCURRENT_GC_ALLOC_MULT : ALLOC_MILD_MB_S;
    }

    public static double effectiveAllocSevere() {
        return CONCURRENT_LOW_PAUSE_GC ? ALLOC_SEVERE_MB_S * CONCURRENT_GC_ALLOC_MULT : ALLOC_SEVERE_MB_S;
    }

    private static MemoryPoolMXBean resolveOldGenPool() {
        try {
            for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
                if (pool.getType() != MemoryType.HEAP) {
                    continue;
                }
                String name = pool.getName().toLowerCase(Locale.ROOT);
                if (name.contains("old") || name.contains("tenured") || name.contains("shenandoah")) {
                    return pool;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static long currentThreadAllocBytes() {
        if (THREAD_ALLOC_BEAN == null) {
            return -1L;
        }
        try {
            return THREAD_ALLOC_BEAN.getCurrentThreadAllocatedBytes();
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    private static com.sun.management.ThreadMXBean resolveThreadAllocBean() {
        try {
            ThreadMXBean bean = ManagementFactory.getThreadMXBean();
            if (bean instanceof com.sun.management.ThreadMXBean sunBean && sunBean.isThreadAllocatedMemorySupported()) {
                if (!sunBean.isThreadAllocatedMemoryEnabled()) {
                    try {
                        sunBean.setThreadAllocatedMemoryEnabled(true);
                    } catch (Throwable ignored) {
                    }
                }
                if (sunBean.isThreadAllocatedMemoryEnabled()) {
                    return sunBean;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static double computeAllocMildThreshold(long maxHeapMb) {
        long heapMb = Math.max(1024L, maxHeapMb);
        return Math.max(256.0D, Math.min(1024.0D, heapMb * 0.09D));
    }

    public void registerWakeupListener(Runnable listener) {
        if (listener != null) {
            wakeupListeners.add(new WeakReference<>(listener));
        }
    }

    public void unregisterWakeupListener(Runnable listener) {
        if (listener == null) {
            return;
        }
        wakeupListeners.removeIf(ref -> {
            Runnable r = ref.get();
            return r == null || r == listener;
        });
    }

    public void onFrame() {
        onFrame(System.nanoTime());
    }

    public void onFrame(long nowNs) {
        long prev = this.lastFrameNs;
        this.lastFrameNs = nowNs;
        this.renderedFrames++;
        if (prev == 0L) {
            return;
        }
        double dtMs = (nowNs - prev) / 1_000_000.0D;
        if (dtMs <= 0.0D) {
            return;
        }
        recordFrameMs(dtMs, nowNs);
    }

    private void recordFrameMs(double dtMs, long nowNs) {
        int gen = this.frameResetGen;
        if (gen != this.observedFrameResetGen) {
            this.observedFrameResetGen = gen;
            this.windowAccumMs = 0.0D;
            this.windowMinMs = Double.POSITIVE_INFINITY;
            this.prevWindowMinMs = Double.POSITIVE_INFINITY;
            this.warmupFrames = 0;
        }
        this.lastFrameDtMs = dtMs;
        double clamped = Math.min(dtMs, 250.0D);
        double ewma = this.frameEwmaMs + 0.15D * (clamped - this.frameEwmaMs);
        this.frameEwmaMs = ewma;
        if (this.initialLoadPending && this.initialLoadFirstFrameNs == 0L) {
            this.initialLoadFirstFrameNs = nowNs;
            this.initialLoadMinUntilNs = nowNs + INITIAL_LOAD_MIN_NS;
            this.initialLoadUntilNs = nowNs + INITIAL_LOAD_MAX_NS;
            this.initialCalmStreak = 0;
        }

        double baseFloor = ChunkLoadConfig.clientPacing ? 1.0D : 4.0D;
        if (this.warmupFrames < 30) {
            this.warmupFrames++;
            this.baselineMs = Math.max(baseFloor, ewma);
        } else {
            this.windowMinMs = Math.min(this.windowMinMs, ewma);
            this.windowAccumMs += clamped;
            if (this.windowAccumMs >= WINDOW_MS) {
                this.prevWindowMinMs = this.windowMinMs;
                this.windowMinMs = Double.POSITIVE_INFINITY;
                this.windowAccumMs = 0.0D;
            }
            double minWindow = Math.min(this.windowMinMs, this.prevWindowMinMs);
            this.baselineMs = Double.isFinite(minWindow) ? Math.max(baseFloor, minWindow) : Math.max(baseFloor, ewma);
        }

        double hitchThreshold = ChunkLoadConfig.clientPacing
            ? Math.max(22.0D, Math.max(this.baselineMs * 1.85D + 4.0D, this.frameEwmaMs * 1.55D))
            : Math.max(20.0D, this.baselineMs * 1.65D + 3.0D);
        if (this.warmupFrames >= 10 && dtMs > hitchThreshold) {
            this.hitchCooldownFrames = 4;
            this.hitchCooldownUntilNs = nowNs + 100_000_000L;
            this.initialCalmStreak = 0;
            if (dtMs > 35.0D && ChunkLoadConfig.clientPacing) {
                int w = Math.max(1, this.maxWorkers);
                int maxCap = w + Math.max(3, w / 2);
                int floor = Math.max(1, w / 3);
                while (true) {
                    int raw = this.clientElasticCap.get();
                    int cur = raw > 0 ? raw : maxCap;
                    int next = Math.max(floor, cur - Math.max(1, cur / 3));
                    if (this.clientElasticCap.compareAndSet(raw, next)) {
                        break;
                    }
                }
                this.calmIntervals = 0;
            }
        } else {
            if (this.hitchCooldownFrames > 0) {
                this.hitchCooldownFrames--;
            }
            if (this.initialLoadUntilNs != 0L) {
                double calmCeiling = Math.max(12.0D, Math.min(20.0D, this.baselineMs * 1.45D));
                if (!isInFrameHitch() && dtMs <= calmCeiling && this.packetQueueSize <= 6 && this.lightQueueSize <= 64) {
                    if (this.initialCalmStreak < INITIAL_CALM_STREAK_TARGET) {
                        this.initialCalmStreak++;
                    }
                } else if (this.initialCalmStreak > 0) {
                    this.initialCalmStreak--;
                }
                if (this.initialLoadPending
                    && this.initialLoadFirstFrameNs != 0L
                    && nowNs >= this.initialLoadMinUntilNs
                    && (this.initialCalmStreak >= INITIAL_CALM_STREAK_TARGET || nowNs >= this.initialLoadUntilNs)) {
                    this.initialLoadPending = false;
                }
            }
        }

        double spikeThreshold = Math.max(2.0D * this.baselineMs, this.baselineMs + 16.0D);
        double hit = dtMs > spikeThreshold ? 1.0D : 0.0D;
        this.spikeRate += 0.03D * (hit - this.spikeRate);
    }

    public void onServerTick(int tickCount, double effTickMs) {
        double clamped = Math.max(0.0D, Math.min(effTickMs, 250.0D));
        synchronized (this.lock) {
            if (clamped > this.serverTickPeakMs) {
                this.serverTickPeakMs = clamped;
            }
            if (tickCount >= 0 && tickCount == this.lastBrakedTick) {
                return;
            }
            this.serverTickMs = clamped;
            double prev = this.serverTickEwmaMs;
            double alpha = clamped > prev ? 0.35D : 0.12D;
            this.serverTickEwmaMs = prev + alpha * (clamped - prev);
            if (clamped > TICK_SEVERE_MS) {
                if (tickCount >= 0) {
                    this.lastBrakedTick = tickCount;
                }
                this.serverHitchTicks = Math.max(this.serverHitchTicks, clamped > 55.0D ? 16 : 10);
                this.calmIntervals = 0;
                this.mildIntervals = 0;
                this.effective = Level.SEVERE;
                float cur = this.sendRate;
                float braked = Math.max(MIN_SEND_RATE, cur * 0.72F);
                if (braked < cur) {
                    this.sendRate = braked;
                }
            } else if (clamped > TICK_MILD_MS) {
                if (tickCount >= 0) {
                    this.lastBrakedTick = tickCount;
                }
                this.serverHitchTicks = Math.max(this.serverHitchTicks, 5);
                this.calmIntervals = 0;
                if (this.effective == Level.CALM) {
                    this.effective = Level.MILD;
                }
            } else if (clamped <= TICK_CALM_EXIT_MS && this.serverHitchTicks > 0) {
                this.serverHitchTicks--;
            }
        }
    }

    public boolean isServerTickPressured() {
        return this.serverHitchTicks > 0 || this.serverTickMs > 38.0D || this.serverTickEwmaMs > 36.0D;
    }

    public boolean isRunning() {
        return running;
    }

    public float sendRate(boolean localMem) {
        float r = this.sendRate;
        return localMem ? r : Math.min(r, MAX_REMOTE_SEND_RATE);
    }

    public Level level() {
        return effective;
    }

    public int targetWorkers() {
        return targetWorkers;
    }

    public void notifyWorldLoadStart() {
        this.initialLoadPending = true;
        this.initialLoadFirstFrameNs = 0L;
        this.initialLoadMinUntilNs = 0L;
        this.initialLoadUntilNs = 0L;
        this.initialCalmStreak = 0;
        this.clientElasticCap.set(Math.max(2, (Math.max(2, this.maxWorkers) + 1) / 2));
    }

    public boolean hasActiveClientFrames() {
        long last = this.lastFrameNs;
        return last != 0L && (System.nanoTime() - last) < FRAME_STALE_NS && this.renderedFrames > 0L;
    }

    public boolean isClientJoiningOrActive() {
        return hasActiveClientFrames()
            || (ChunkLoadConfig.isClientEnv() && this.initialLoadPending && TickBudget.hasOnlinePlayers());
    }

    public boolean isInitialWorldLoadWindow() {
        if (ChunkLoadConfig.isClientEnv()
            && this.initialLoadPending
            && this.initialLoadFirstFrameNs == 0L
            && TickBudget.hasOnlinePlayers()) {
            return true;
        }
        if (!hasActiveClientFrames()) {
            return false;
        }
        long now = System.nanoTime();
        if (this.initialLoadMinUntilNs != 0L && now < this.initialLoadMinUntilNs) {
            return true;
        }
        if (this.initialLoadUntilNs != 0L && now < this.initialLoadUntilNs && this.initialCalmStreak < INITIAL_CALM_STREAK_TARGET) {
            return true;
        }
        if (this.initialLoadPending && this.initialLoadFirstFrameNs != 0L) {
            this.initialLoadPending = false;
        }
        return false;
    }

    public boolean isInFrameHitch() {
        if (!hasActiveClientFrames()) {
            return false;
        }
        if (this.hitchCooldownFrames > 0) {
            return true;
        }
        long until = this.hitchCooldownUntilNs;
        return until != 0L && System.nanoTime() < until;
    }

    public boolean isRenderBusy() {
        return hasActiveClientFrames() && this.renderBusy;
    }

    public float renderLoad() {
        return hasActiveClientFrames() ? this.renderLoad : 0.0F;
    }

    public void setRenderBusy(boolean busy) {
        this.renderBusy = busy;
    }

    public void setRenderLoad(float load) {
        this.renderLoad = Math.clamp(load, 0.0F, 1.0F);
    }

    public void setPacketQueueSize(int sz) {
        this.packetQueueSize = Math.max(0, sz);
    }

    public void setLightQueueSize(int sz) {
        this.lightQueueSize = Math.max(0, sz);
    }

    public void recordClientWorldSections(int sections) {
        this.clientWorldSections = Math.clamp(sections, 8, 128);
    }

    public int inFlightCap(int configuredWorkers) {
        int w = Math.max(1, configuredWorkers);
        if (isClientJoiningOrActive()) {
            if (ChunkLoadConfig.clientPacing) {
                if (this.integratedGpu) {
                    int igpuCap = Math.max(2, Math.min(4, (w + 1) / 2));
                    if (this.effective == Level.SEVERE
                        || this.lastGcFraction > 0.10D
                        || isAllocSevere()
                        || this.renderLoad >= 0.70F) {
                        return Math.max(1, Math.min(2, igpuCap));
                    }
                    if (this.effective == Level.MILD
                        || isInitialWorldLoadWindow()
                        || isInFrameHitch()
                        || isServerTickPressured()
                        || this.renderBusy) {
                        return Math.max(2, igpuCap - 1);
                    }
                    return igpuCap;
                }
                int maxCap = w + Math.max(3, w / 2);
                int elastic = this.clientElasticCap.get();
                if (elastic <= 0) {
                    elastic = maxCap;
                }
                if (isInitialWorldLoadWindow()) {
                    if (!hasActiveClientFrames()) {
                        return w;
                    }
                    int initMax = this.calmIntervals >= 3 ? Math.max(3, (w * 2) / 3) : Math.max(2, (w + 1) / 2);
                    return Math.max(2, Math.min(elastic, initMax));
                }
                if (isHeapSevere()) {
                    return Math.max(1, Math.min(elastic, Math.max(1, w / 3)));
                }
                if (this.effective == Level.SEVERE
                    || this.lastGcFraction > 0.12D
                    || isAllocSevere()
                    || this.renderLoad >= 0.85F) {
                    int severeCap = w >= 2 ? Math.max(2, (w + 1) / 2) : 1;
                    return Math.max(1, Math.min(elastic, severeCap));
                }
                if (this.effective == Level.MILD
                    || isInFrameHitch()
                    || isServerTickPressured()
                    || isHeapPressured()
                    || isAllocPressured()
                    || this.renderBusy
                    || this.renderLoad >= 0.55F) {
                    int mildCap = Math.max(2, (w * 2) / 3);
                    return Math.max(1, Math.min(elastic, mildCap));
                }
                return Math.max(2, Math.min(maxCap, elastic));
            }
            if (this.effective == Level.SEVERE || this.lastGcFraction > 0.10D || isAllocSevere()) {
                return Math.max(2, (w * 2) / 3);
            }
            if (this.effective == Level.MILD
                || isInitialWorldLoadWindow()
                || isInFrameHitch()
                || isServerTickPressured()
                || isAllocPressured()) {
                return Math.max(2, w + 1);
            }
            return w + Math.max(2, w / 2);
        }
        if (TickBudget.hasOnlinePlayers()) {
            if (this.effective == Level.SEVERE || this.lastGcFraction > 0.10D || isAllocSevere()) {
                return Math.max(2, (w * 3) / 4);
            }
            if (this.effective == Level.MILD || isServerTickPressured() || isAllocPressured()) {
                return Math.max(2, w + Math.max(1, w / 4));
            }
        }
        if (w == 1) {
            return 2;
        }
        if (w <= 4) {
            return w + 4;
        }
        if (w <= 8) {
            return w + 8;
        }
        if (w <= 16) {
            return w * 2;
        }
        return w * 3;
    }

    public boolean isIntegratedGpu() {
        return integratedGpu;
    }

    public void setIntegratedGpu(boolean igpu) {
        this.integratedGpu = igpu;
    }

    public boolean isAllocPressured() {
        return (hasActiveClientFrames() || TickBudget.hasOnlinePlayers())
            && this.allocEwmaMbPerSec > effectiveAllocMild();
    }

    public boolean isAllocSevere() {
        return (hasActiveClientFrames() || TickBudget.hasOnlinePlayers())
            && this.allocEwmaMbPerSec > effectiveAllocSevere();
    }

    public boolean isHeapPressured() {
        return hasActiveClientFrames()
            && (this.heapFreeHeadroom < 0.08D
            || (this.heapFreeHeadroom < effectiveHeadroomMild() && this.lastGcFraction > 0.03D));
    }

    public boolean isHeapSevere() {
        return hasActiveClientFrames()
            && (this.heapFreeHeadroom < 0.05D
            || (this.heapFreeHeadroom < effectiveHeadroomSevere() && this.lastGcFraction > 0.08D));
    }

    public void addWorkerAllocBytes(long bytes) {
        if (bytes > 0L) {
            this.workerAllocBytes.add(bytes);
        }
    }

    public void recordAllocRate(double mbPerSec) {
        if (!hasActiveClientFrames() && !TickBudget.hasOnlinePlayers()) {
            return;
        }
        double clamped = Math.clamp(mbPerSec, 0.0D, 16_384.0D);
        this.allocRateMbPerSec = clamped;
        double prev = this.allocEwmaMbPerSec;
        double alpha = clamped > prev ? 0.35D : 0.15D;
        this.allocEwmaMbPerSec = prev + alpha * (clamped - prev);
    }

    public void start(int maxWorkers, Consumer<String> logSink) {
        synchronized (this.lock) {
            if (running) {
                this.maxWorkers = Math.max(1, maxWorkers);
                this.targetWorkers = this.maxWorkers;
                return;
            }
            this.maxWorkers = Math.max(1, maxWorkers);
            this.minSendRateFloor = logSink != null ? LIVE_MIN_SEND_RATE : MIN_SEND_RATE;
            this.targetWorkers = this.maxWorkers;
            this.log = logSink;
            resetLocked();
            List<GarbageCollectorMXBean> beans = new ArrayList<>();
            try {
                for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
                    String n = bean.getName();
                    if (!n.contains("Concurrent") && !n.contains("Cycles")) {
                        beans.add(bean);
                    }
                }
            } catch (Throwable ignored) {
                beans.clear();
            }
            this.gcBeans = beans.toArray(new GarbageCollectorMXBean[0]);
            this.lastGcPauseMs = totalGcPauseMs();
            this.lastGcWallNs = System.nanoTime();
            this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
                boolean isClient = ChunkLoadConfig.isClientEnv();
                Thread t = new Thread(() -> {
                    if (isClient) {
                        ThreadHints.enableClientBackgroundHint();
                    }
                    r.run();
                }, "argon-chunk-gov");
                t.setDaemon(true);
                t.setPriority(WorkerPool.workerPriority(isClient));
                return t;
            });
            this.running = true;
            this.executor.scheduleWithFixedDelay(this::safeStep, INTERVAL_MS, INTERVAL_MS, TimeUnit.MILLISECONDS);
        }
    }

    public void updateMaxWorkers(int nextMax) {
        synchronized (this.lock) {
            this.maxWorkers = Math.max(1, nextMax);
            this.targetWorkers = this.maxWorkers;
        }
    }

    public void resetSession() {
        synchronized (this.lock) {
            resetLocked();
        }
    }

    private void resetLocked() {
        this.calmIntervals = 0;
        this.mildIntervals = 0;
        this.frameEwmaMs = 16.7D;
        this.baselineMs = 16.7D;
        this.spikeRate = 0.0D;
        this.lastFrameNs = 0L;
        this.renderedFrames = 0L;
        this.lastFrameDtMs = 16.7D;
        this.windowAccumMs = 0.0D;
        this.windowMinMs = Double.POSITIVE_INFINITY;
        this.prevWindowMinMs = Double.POSITIVE_INFINITY;
        this.warmupFrames = 0;
        this.frameResetGen++;
        this.hitchCooldownFrames = 0;
        this.hitchCooldownUntilNs = 0L;
        this.initialLoadPending = false;
        this.initialLoadFirstFrameNs = 0L;
        this.initialLoadMinUntilNs = 0L;
        this.initialLoadUntilNs = 0L;
        this.initialCalmStreak = 0;
        this.clientElasticCap.set(0);
        this.heapFreeHeadroom = 1.0D;
        this.workerAllocBytes.reset();
        this.lastClientAllocWallNs = 0L;
        this.serverTickMs = 0.0D;
        this.serverTickEwmaMs = 0.0D;
        this.serverTickPeakMs = 0.0D;
        this.serverHitchTicks = 0;
        this.lastBrakedTick = -1;
        this.clientWorldSections = 24;
        this.renderBusy = false;
        this.renderLoad = 0.0F;
        this.packetQueueSize = 0;
        this.lightQueueSize = 0;
        this.allocRateMbPerSec = 0.0D;
        this.allocEwmaMbPerSec = 0.0D;
        this.lastGcPauseMs = 0L;
        this.lastGcWallNs = 0L;
        this.lastGcSpikeHoldUntilNs = 0L;
        this.lastGcFraction = 0.0D;
        this.lastAllocThreadIds = null;
        this.lastAllocTotalBytes = -1L;
        this.lastAllocWallNs = 0L;
        this.effective = Level.CALM;
        this.sendRate = MAX_LOCAL_SEND_RATE;
        this.targetWorkers = Math.max(1, this.maxWorkers);
    }

    public void stop() {
        ScheduledExecutorService exec;
        synchronized (this.lock) {
            this.running = false;
            exec = this.executor;
            this.executor = null;
            resetLocked();
        }
        if (exec != null) {
            exec.shutdownNow();
        }
    }

    private void safeStep() {
        try {
            Level measured = measure();
            applyControl(measured);
        } catch (Throwable ignored) {
        }
    }

    private Level measure() {
        Level level = Level.CALM;
        double curTick;
        double peakTick;
        synchronized (this.lock) {
            curTick = this.serverTickMs;
            peakTick = Math.max(curTick, this.serverTickPeakMs);
            this.serverTickPeakMs = curTick;
            if (curTick <= TICK_CALM_EXIT_MS) {
                this.serverTickEwmaMs += 0.25D * (curTick - this.serverTickEwmaMs);
                if (this.serverHitchTicks > 0) {
                    this.serverHitchTicks = Math.max(0, this.serverHitchTicks - 2);
                }
            }
        }
        double ewmaTick = this.serverTickEwmaMs;
        Level curEff = this.effective;
        if (peakTick > TICK_SEVERE_MS || ewmaTick > TICK_SEVERE_MS - 2.0D) {
            level = Level.SEVERE;
        } else if (peakTick > TICK_MILD_MS
            || ewmaTick > TICK_MILD_MS - 1.0D
            || this.serverHitchTicks > 0
            || (curEff == Level.SEVERE && (peakTick > TICK_SEVERE_EXIT_MS || ewmaTick > TICK_CALM_EXIT_MS))
            || (curEff == Level.MILD && (peakTick > TICK_CALM_EXIT_MS || ewmaTick > TICK_CALM_EXIT_MS))) {
            level = maxLevel(level, Level.MILD);
        }

        long last = this.lastFrameNs;
        boolean framesValid = last != 0L && (System.nanoTime() - last) < FRAME_STALE_NS;
        if (framesValid) {
            double ewma = this.frameEwmaMs;
            double base = this.baselineMs;
            double spikes = this.spikeRate;
            double sevEwma = ChunkLoadConfig.clientPacing ? Math.max(33.3D, base * 2.4D + 8.0D) : base * 2.0D + 4.0D;
            double mildEwma = ChunkLoadConfig.clientPacing ? Math.max(18.0D, base * 1.6D + 4.0D) : base * 1.4D + 2.0D;
            if (ewma > sevEwma || spikes > SPIKE_SEVERE) {
                level = Level.SEVERE;
            } else if (ewma > mildEwma || spikes > SPIKE_MILD) {
                level = maxLevel(level, Level.MILD);
            }
        }

        long nowNs = System.nanoTime();
        boolean live = framesValid || TickBudget.hasOnlinePlayers();
        if (ChunkLoadConfig.isClientEnv() || live) {
            double gcFrac = sampleGcFraction(nowNs);
            if (gcFrac > GC_SEVERE) {
                level = Level.SEVERE;
            } else if (gcFrac > GC_MILD) {
                level = maxLevel(level, Level.MILD);
            }
        } else {
            synchronized (this.lock) {
                this.lastGcWallNs = 0L;
                this.lastGcFraction = 0.0D;
            }
        }

        if (!live) {
            this.allocRateMbPerSec = 0.0D;
            this.allocEwmaMbPerSec = 0.0D;
            this.lastAllocThreadIds = null;
            this.lastAllocTotalBytes = -1L;
            this.lastAllocWallNs = 0L;
        } else if (framesValid || ChunkLoadConfig.isClientEnv()) {
            sampleHeapHeadroom();
            sampleWorkerAllocAdder(nowNs);
            boolean heapSevere = this.heapFreeHeadroom < 0.05D
                || (this.heapFreeHeadroom < effectiveHeadroomSevere() && this.lastGcFraction > 0.08D);
            boolean heapMild = this.heapFreeHeadroom < 0.08D
                || (this.heapFreeHeadroom < effectiveHeadroomMild() && this.lastGcFraction > 0.03D);
            if (heapSevere || this.allocEwmaMbPerSec > effectiveAllocSevere()) {
                level = Level.SEVERE;
            } else if (heapMild || this.allocEwmaMbPerSec > effectiveAllocMild()) {
                level = maxLevel(level, Level.MILD);
            }
        } else {
            sampleWorkerAllocBean(nowNs);
            if (this.allocEwmaMbPerSec > effectiveAllocSevere()) {
                level = Level.SEVERE;
            } else if (this.allocEwmaMbPerSec > effectiveAllocMild()) {
                level = maxLevel(level, Level.MILD);
            }
        }
        return level;
    }

    private double sampleGcFraction(long nowNs) {
        long prevWall = this.lastGcWallNs;
        if (prevWall != 0L
            && TaskQueue.inFlightCount() == 0
            && ChunkEngine.get().areaLock().activeCount() == 0
            && !isServerTickPressured()
            && this.effective == Level.CALM
            && (nowNs - prevWall) < 500_000_000L) {
            return this.lastGcFraction;
        }
        long pauseMs = totalGcPauseMs();
        synchronized (this.lock) {
            long prevWallNs = this.lastGcWallNs;
            double frac = 0.0D;
            if (prevWallNs != 0L) {
                double wallMs = (nowNs - prevWallNs) / 1_000_000.0D;
                long delta = Math.max(0L, pauseMs - this.lastGcPauseMs);
                if (wallMs > 0.0D) {
                    frac = delta / wallMs;
                }
                if (delta > 25L) {
                    this.lastGcSpikeHoldUntilNs = nowNs + 400_000_000L;
                }
            }
            double prev = this.lastGcFraction;
            double alpha = frac > prev ? 0.65D : 0.25D;
            double smoothed = prev + alpha * (frac - prev);
            if (nowNs < this.lastGcSpikeHoldUntilNs) {
                smoothed = Math.max(smoothed, GC_MILD + 0.01D);
            }
            this.lastGcFraction = smoothed;
            this.lastGcPauseMs = pauseMs;
            this.lastGcWallNs = nowNs;
            return smoothed;
        }
    }

    private void sampleHeapHeadroom() {
        long maxMem = Runtime.getRuntime().maxMemory();
        if (maxMem <= 0L || maxMem == Long.MAX_VALUE) {
            return;
        }
        long used = -1L;
        if (OLD_GEN_POOL != null) {
            try {
                MemoryUsage usage = OLD_GEN_POOL.getUsage();
                if (usage != null && usage.getUsed() >= 0L) {
                    used = usage.getUsed();
                }
            } catch (Throwable ignored) {
            }
        }
        if (used < 0L) {
            Runtime rt = Runtime.getRuntime();
            used = Math.max(0L, rt.totalMemory() - rt.freeMemory());
        }
        this.heapFreeHeadroom = Math.clamp((double) Math.max(0L, maxMem - used) / (double) maxMem, 0.0D, 1.0D);
    }

    private void sampleWorkerAllocAdder(long nowNs) {
        long prevNs = this.lastClientAllocWallNs;
        if (prevNs == 0L) {
            this.workerAllocBytes.reset();
            this.lastClientAllocWallNs = nowNs;
            return;
        }
        long elapsed = nowNs - prevNs;
        if (elapsed < 250_000_000L) {
            return;
        }
        long delta = this.workerAllocBytes.sumThenReset();
        this.lastClientAllocWallNs = nowNs;
        if (delta <= 0L && TaskQueue.inFlightCount() == 0 && ChunkEngine.get().areaLock().activeCount() == 0) {
            double decayed = this.allocEwmaMbPerSec * 0.85D;
            this.allocEwmaMbPerSec = decayed < 0.1D ? 0.0D : decayed;
            this.allocRateMbPerSec = 0.0D;
            return;
        }
        recordAllocRate((Math.max(0L, delta) / (1024.0D * 1024.0D)) / (elapsed / 1_000_000_000.0D));
    }

    private void sampleWorkerAllocBean(long nowNs) {
        if (THREAD_ALLOC_BEAN == null) {
            return;
        }
        if (TaskQueue.inFlightCount() == 0) {
            double decayed = this.allocEwmaMbPerSec * 0.85D;
            this.allocEwmaMbPerSec = decayed < 0.1D ? 0.0D : decayed;
            this.allocRateMbPerSec = 0.0D;
            this.lastAllocWallNs = 0L;
            return;
        }
        long[] ids = ChunkEngine.get().workerPool().activeThreadIds();
        if (ids.length == 0) {
            this.lastAllocThreadIds = null;
            this.lastAllocTotalBytes = -1L;
            this.lastAllocWallNs = 0L;
            return;
        }
        if (this.lastAllocWallNs != 0L && (nowNs - this.lastAllocWallNs) < 500_000_000L) {
            return;
        }
        long[] bytes = THREAD_ALLOC_BEAN.getThreadAllocatedBytes(ids);
        long total = 0L;
        for (long b : bytes) {
            if (b > 0L) {
                total += b;
            }
        }
        if (ids == this.lastAllocThreadIds && this.lastAllocTotalBytes >= 0L && this.lastAllocWallNs != 0L) {
            long delta = total - this.lastAllocTotalBytes;
            double wallSec = (nowNs - this.lastAllocWallNs) / 1_000_000_000.0D;
            if (delta >= 0L && wallSec >= 0.02D) {
                recordAllocRate((delta / (1024.0D * 1024.0D)) / wallSec);
            }
        }
        this.lastAllocThreadIds = ids;
        this.lastAllocTotalBytes = total;
        this.lastAllocWallNs = nowNs;
    }

    private void applyControl(Level level) {
        boolean wake = false;
        synchronized (this.lock) {
            Level prevEff = this.effective;
            int prevCap = this.clientElasticCap.get();
            float rate = this.sendRate;
            boolean pressured = isServerTickPressured();
            float floor = pressured ? MIN_SEND_RATE : this.minSendRateFloor;

            switch (level) {
                case SEVERE -> {
                    calmIntervals = 0;
                    mildIntervals = 0;
                    rate = Math.max(floor, rate * 0.75F);
                    effective = Level.SEVERE;
                }
                case MILD -> {
                    calmIntervals = 0;
                    mildIntervals++;
                    float mildFloor = pressured ? Math.max(MIN_SEND_RATE, 12.0F) : floor;
                    rate = Math.max(mildFloor, rate * 0.90F);
                    if (effective == Level.CALM) {
                        effective = Level.MILD;
                    }
                }
                case CALM -> {
                    mildIntervals = 0;
                    calmIntervals++;
                    if (calmIntervals >= 2) {
                        rate = Math.min(MAX_LOCAL_SEND_RATE, rate + 4.0F);
                    }
                    if (calmIntervals % 2 == 0) {
                        if (effective == Level.SEVERE) {
                            effective = Level.MILD;
                        } else if (effective == Level.MILD) {
                            effective = Level.CALM;
                        }
                    }
                }
            }

            this.sendRate = rate;
            if (hasActiveClientFrames()) {
                int w = Math.max(1, this.maxWorkers);
                int maxCap = w + Math.max(3, w / 2);
                int rawCap = this.clientElasticCap.get();
                int curCap = rawCap > 0 ? rawCap : maxCap;
                boolean gcSevere = this.heapFreeHeadroom < 0.05D
                    || (this.heapFreeHeadroom < effectiveHeadroomSevere() && this.lastGcFraction > 0.08D);
                boolean gcMild = this.heapFreeHeadroom < 0.08D
                    || (this.heapFreeHeadroom < effectiveHeadroomMild() && this.lastGcFraction > 0.03D);
                if (isInitialWorldLoadWindow()) {
                    int initMax = Math.max(3, (w * 2) / 3);
                    if (level == Level.SEVERE || gcSevere) {
                        curCap = Math.max(2, w / 3);
                    } else if (level == Level.CALM && calmIntervals > 0 && (calmIntervals % 2) == 0 && curCap < initMax) {
                        curCap = Math.min(initMax, curCap + 1);
                    }
                } else if (level == Level.SEVERE || gcSevere || this.renderLoad >= 0.90F) {
                    curCap = Math.max(Math.max(1, w / 3), curCap - Math.max(1, curCap / 4));
                } else if (level == Level.MILD || gcMild || this.renderBusy) {
                    curCap = Math.max(Math.min(curCap, Math.max(2, (w * 3) / 4)), Math.max(1, w / 3));
                } else if (calmIntervals >= 3) {
                    curCap = Math.min(maxCap, curCap + Math.max(1, w / 4));
                }
                int published = curCap;
                while (true) {
                    int latest = this.clientElasticCap.get();
                    if (latest == rawCap) {
                        if (this.clientElasticCap.compareAndSet(rawCap, curCap)) {
                            published = curCap;
                            break;
                        }
                    } else {
                        int merged = Math.min(latest > 0 ? latest : maxCap, curCap);
                        if (this.clientElasticCap.compareAndSet(latest, merged)) {
                            published = merged;
                            break;
                        }
                    }
                }
                if (published > prevCap) {
                    wake = true;
                }
            }
            if (this.effective.ordinal() < prevEff.ordinal()) {
                wake = true;
            }
            maybeLog(level);
        }
        if (wake) {
            TaskQueue.wakeIfQueued();
            ChunkEngine.get().areaLock().pumpPending();
            wakeDispatchers();
        }
    }

    public void wakeDispatchers() {
        if (wakeupListeners.isEmpty()) {
            return;
        }
        boolean dead = false;
        for (WeakReference<Runnable> ref : wakeupListeners) {
            Runnable r = ref.get();
            if (r != null) {
                try {
                    r.run();
                } catch (Throwable ignored) {
                }
            } else {
                dead = true;
            }
        }
        if (dead) {
            wakeupListeners.removeIf(ref -> ref.get() == null);
        }
    }

    private long totalGcPauseMs() {
        GarbageCollectorMXBean[] beans = this.gcBeans;
        long total = 0L;
        for (GarbageCollectorMXBean bean : beans) {
            long t = bean.getCollectionTime();
            if (t > 0L) {
                total += t;
            }
        }
        return total;
    }

    private void maybeLog(Level measured) {
        Consumer<String> sink = this.log;
        if (sink == null) {
            return;
        }
        if (measured == Level.CALM && effective == Level.CALM && serverTickMs <= 0.0D && !hasActiveClientFrames()) {
            return;
        }
        long now = System.nanoTime();
        if (now - lastLogNs < 1_000_000_000L) {
            return;
        }
        lastLogNs = now;
        sink.accept(String.format(
            "chunk gov level=%s eff=%s workers=%d/%d cap=%d rate=%.0f frame=%.1fms tick=%.1fms gc=%.1f%% alloc=%.0fMB/s free=%.0f%%",
            measured, effective, targetWorkers, maxWorkers, clientElasticCap.get(), sendRate, frameEwmaMs,
            serverTickMs, lastGcFraction * 100.0D, allocEwmaMbPerSec, heapFreeHeadroom * 100.0D
        ));
    }

    private static Level maxLevel(Level a, Level b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
