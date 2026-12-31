package dev.qborder.argon.pregen;

import dev.qborder.argon.cfg.ArgonLog;
import java.io.IOException;
import net.minecraft.server.level.ServerLevel;

public final class PregenRuns {
    public record Result(boolean started, boolean warning, String message) {
    }

    private static volatile BatchPregen active;

    private PregenRuns() {
    }

    public static synchronized boolean isRunning() {
        return active != null && active.isRunning();
    }

    public static BatchPregen current() {
        return active;
    }

    public static String areaText(int sizeBlocks, ChunkBatchPlan.Shape shape) {
        if (shape == ChunkBatchPlan.Shape.CIRCLE) {
            return "circle diameter " + sizeBlocks + " (radius " + (sizeBlocks / 2) + ")";
        }
        return sizeBlocks + "x" + sizeBlocks + " square";
    }

    public static synchronized Result start(
        ServerLevel level,
        int sizeBlocks,
        ChunkBatchPlan.Shape shape,
        int centerX,
        int centerZ
    ) {
        if (!PregenConfig.enabled) {
            return new Result(false, true, "World Pregenerator is disabled in Argon settings.");
        }
        if (PregenConfig.isMoonriseLoaded()) {
            return new Result(false, false, "Moonrise is installed; World Pregenerator disables itself to avoid chunk-system conflicts.");
        }
        if (isRunning()) {
            return new Result(false, true, "A pregen run is already active.");
        }
        if (sizeBlocks <= 0) {
            return new Result(false, false, "Size must be positive.");
        }
        int fittedBatch = PregenConfig.fitBatchToHeap(PregenConfig.batchSizeBlocks, PregenConfig.freeHeapBytes());
        ChunkBatchPlan plan = new ChunkBatchPlan(sizeBlocks, fittedBatch, centerX, centerZ, shape);
        PregenConfig.Depth depth = PregenConfig.parsedDepth();
        plan.coverRing(depth == PregenConfig.Depth.FULL);

        PregenSaveFile saveFile;
        try {
            saveFile = PregenSaveFile.load(level);
            if (saveFile.seedChanged()) {
                ArgonLog.warn("world seed changed, resetting pregen tracking for {}", level.dimension().identifier());
            }
        } catch (IOException e) {
            return new Result(false, false, "Could not load pregen state: " + e.getMessage());
        }

        BatchPregen task = new BatchPregen(
            level,
            plan,
            saveFile,
            sizeBlocks,
            centerX,
            centerZ,
            fittedBatch,
            PregenConfig.effectiveThreads(),
            depth,
            PregenConfig.skipExistingChunks,
            PregenConfig.releaseMemoryEachBatch
        );
        active = task;
        task.start();
        return new Result(true, false, "Started " + areaText(sizeBlocks, shape) + " at [" + centerX + ", " + centerZ + "] (batch=" + fittedBatch + ", threads=" + PregenConfig.effectiveThreads() + ").");
    }

    public static synchronized Result resume(ServerLevel level) {
        if (!PregenConfig.enabled) {
            return new Result(false, true, "World Pregenerator is disabled in Argon settings.");
        }
        if (PregenConfig.isMoonriseLoaded()) {
            return new Result(false, false, "Moonrise is installed; World Pregenerator disables itself to avoid chunk-system conflicts.");
        }
        if (isRunning()) {
            return new Result(false, true, "A pregen run is already active.");
        }
        PregenSaveFile saveFile;
        try {
            saveFile = PregenSaveFile.load(level);
        } catch (IOException e) {
            return new Result(false, false, "Could not read pregen state: " + e.getMessage());
        }
        if (!saveFile.hasLastRun() || saveFile.lastSizeBlocks() <= 0) {
            return new Result(false, true, "No previous pregen run found in this dimension.");
        }
        return start(level, saveFile.lastSizeBlocks(), saveFile.lastShape(), saveFile.lastCenterX(), saveFile.lastCenterZ());
    }

    public static synchronized boolean stop() {
        BatchPregen task = active;
        if (task == null || !task.isRunning()) {
            return false;
        }
        task.requestStop();
        return true;
    }

    static synchronized void onFinished(BatchPregen task) {
        if (active == task) {
            active = null;
        }
    }
}
