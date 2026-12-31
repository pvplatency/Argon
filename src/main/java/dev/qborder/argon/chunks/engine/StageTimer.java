package dev.qborder.argon.chunks.engine;

import java.util.concurrent.atomic.LongAdder;

public final class StageTimer {
    public enum Stage {
        STRUCTURE_STARTS,
        BIOMES,
        NOISE,
        SURFACE,
        CARVERS,
        FEATURES,
        LIGHT,
        DISK_IO
    }

    public static volatile boolean profilingEnabled = false;

    private final LongAdder[] totalNanos = new LongAdder[Stage.values().length];
    private final LongAdder[] completedOps = new LongAdder[Stage.values().length];
    private final LongAdder activeWorldgenTasks = new LongAdder();

    public StageTimer() {
        for (int i = 0; i < totalNanos.length; i++) {
            totalNanos[i] = new LongAdder();
            completedOps[i] = new LongAdder();
        }
    }

    public static boolean isProfilingEnabled() {
        return profilingEnabled;
    }

    public static void setProfilingEnabled(boolean enabled) {
        profilingEnabled = enabled;
    }

    public void enterWorldgenTask() {
        activeWorldgenTasks.increment();
    }

    public void exitWorldgenTask() {
        activeWorldgenTasks.decrement();
    }

    public long activeWorldgenCount() {
        return Math.max(0L, activeWorldgenTasks.sum());
    }

    public boolean isBackpressured(int workers) {
        return activeWorldgenCount() > Math.max(8L, workers * 2L);
    }

    public void record(Stage stage, long elapsedNanos) {
        int idx = stage.ordinal();
        totalNanos[idx].add(Math.max(0L, elapsedNanos));
        completedOps[idx].increment();
        if (profilingEnabled) {
            ChunkStats.get().recordStage(stage);
        }
    }

    public double averageMillis(Stage stage) {
        int idx = stage.ordinal();
        long ops = completedOps[idx].sum();
        return ops <= 0L ? 0.0D : (totalNanos[idx].sum() / (double) ops) / 1_000_000.0D;
    }

    public long totalOps(Stage stage) {
        return completedOps[stage.ordinal()].sum();
    }

    public void reset() {
        for (int i = 0; i < totalNanos.length; i++) {
            totalNanos[i].reset();
            completedOps[i].reset();
        }
    }
}
