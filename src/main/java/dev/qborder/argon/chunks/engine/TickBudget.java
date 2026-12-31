package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.util.Arrays;
import net.minecraft.server.MinecraftServer;

public final class TickBudget {
    public static final float MAX_LOCAL_CHUNKS_PER_TICK = 64.0F;
    public static final float MAX_REMOTE_CHUNKS_PER_TICK = 48.0F;
    public static final float LIVE_LOCAL_BATCH_CAP = 36.0F;
    public static final float LIVE_REMOTE_BATCH_CAP = 32.0F;

    private static volatile double lastTickMs = 5.0D;
    private static final int WINDOW = 20;
    private static final Object RING_LOCK = new Object();
    private static final double[] RING = new double[WINDOW];
    private static int ringIdx;
    private static int ringCount;
    private static volatile double smoothedMs = 5.0D;
    private static volatile double peakMs = 5.0D;
    private static volatile int lastAccumTick = -1;
    private static volatile double accumMs;
    private static volatile int lastGovTick = -1;
    private static volatile int lastFullTick = -1;
    private static volatile int onlinePlayers;
    private static final ThreadLocal<int[]> MANAGED_BLOCK_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private TickBudget() {
    }

    public static void enterManagedBlock() {
        MANAGED_BLOCK_DEPTH.get()[0]++;
    }

    public static void exitManagedBlock() {
        int[] d = MANAGED_BLOCK_DEPTH.get();
        if (d[0] > 0) {
            d[0]--;
        }
    }

    public static boolean isInManagedBlock() {
        return MANAGED_BLOCK_DEPTH.get()[0] > 0;
    }

    public static void resetSession() {
        lastTickMs = 5.0D;
        synchronized (RING_LOCK) {
            Arrays.fill(RING, 0.0D);
            ringIdx = 0;
            ringCount = 0;
        }
        smoothedMs = 5.0D;
        peakMs = 5.0D;
        lastAccumTick = -1;
        accumMs = 0.0D;
        lastGovTick = -1;
        lastFullTick = -1;
        onlinePlayers = 0;
    }

    public static void recordFullTickMs(int tickCount, double fullMs) {
        if (fullMs < 0.0D) {
            return;
        }
        lastFullTick = tickCount;
        lastTickMs = fullMs;
        double avg;
        double max = 0.0D;
        synchronized (RING_LOCK) {
            RING[ringIdx] = fullMs;
            ringIdx = (ringIdx + 1) % WINDOW;
            if (ringCount < WINDOW) {
                ringCount++;
            }
            double sum = 0.0D;
            for (int i = 0; i < ringCount; i++) {
                double v = RING[i];
                sum += v;
                if (v > max) {
                    max = v;
                }
            }
            avg = sum / ringCount;
        }
        smoothedMs = avg;
        peakMs = max;
    }

    public static void recordDimTickMs(int tickCount, double tickMs) {
        if (tickMs < 0.0D || tickCount == lastFullTick) {
            return;
        }
        if (tickCount != lastAccumTick) {
            lastAccumTick = tickCount;
            accumMs = tickMs;
        } else {
            accumMs += tickMs;
        }
        if (lastFullTick < 0 || accumMs > lastTickMs) {
            lastTickMs = accumMs;
        }
    }

    public static void recordOnlinePlayers(int count) {
        onlinePlayers = Math.max(0, count);
    }

    public static boolean hasOnlinePlayers() {
        return onlinePlayers > 0;
    }

    public static int onlinePlayerCount() {
        return onlinePlayers;
    }

    public static boolean claimGovTick(int tickCount) {
        if (tickCount == lastGovTick) {
            return false;
        }
        lastGovTick = tickCount;
        return true;
    }

    public static double lastRecordedTickMs() {
        return lastTickMs;
    }

    public static double smoothedTickMs() {
        return smoothedMs;
    }

    public static double recentPeakTickMs() {
        return peakMs;
    }

    public static double measureEffectiveTickMs(MinecraftServer server) {
        if (server == null) {
            return 0.0D;
        }
        double avgMs = server.getAverageTickTimeNanos() / 1_000_000.0D;
        return Math.max(avgMs, lastTickMs);
    }

    public static long pollDrainBudgetNs(boolean active, double effTickMs, boolean pressured) {
        if (!active) {
            return Long.MAX_VALUE;
        }
        if (ChunkLoadConfig.clientPacing && FrameGuard.get().hasActiveClientFrames()) {
            if (effTickMs >= 38.0D) {
                return 4_000_000L;
            }
            if (effTickMs >= 28.0D || pressured) {
                return 7_000_000L;
            }
            return 12_000_000L;
        }
        if (effTickMs >= 38.0D) {
            return 4_000_000L;
        }
        if (effTickMs >= 30.0D || pressured) {
            return 8_000_000L;
        }
        return Long.MAX_VALUE;
    }

    public static float chunkSendRate(boolean localMem, double effTickMs) {
        FrameGuard gov = FrameGuard.get();
        if (gov.isRunning()) {
            float liveCap = localMem ? LIVE_LOCAL_BATCH_CAP : LIVE_REMOTE_BATCH_CAP;
            float rate = Math.min(liveCap, gov.sendRate(localMem));
            if (effTickMs > 35.0D) {
                return Math.min(rate, localMem ? 8.0F : 6.0F);
            }
            if (effTickMs > 28.0D) {
                return Math.min(rate, localMem ? 16.0F : 12.0F);
            }
            return rate;
        }
        float cap = localMem ? MAX_LOCAL_CHUNKS_PER_TICK : MAX_REMOTE_CHUNKS_PER_TICK;
        if (effTickMs <= 22.0D) {
            return cap;
        }
        if (effTickMs <= 30.0D) {
            return Math.min(cap, 32.0F);
        }
        if (effTickMs <= 40.0D) {
            return Math.min(cap, 16.0F);
        }
        return 4.0F;
    }
}
