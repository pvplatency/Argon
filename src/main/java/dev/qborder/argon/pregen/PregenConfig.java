package dev.qborder.argon.pregen;

import com.google.gson.JsonObject;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class PregenConfig {
    public enum TerrainPipeline { AUTO, FUSED, VANILLA }
    public enum Depth { FULL, FEATURES, TERRAIN }
    public enum ParallelFeatures { AUTO, ALWAYS }

    public static final int DEFAULT_BATCH_SIZE = 1000;
    public static final int MIN_BATCH_SIZE = 256;
    public static final int MAX_BATCH_SIZE = 10_000;
    public static final int MAX_THREADS = 128;
    public static final int PADDING = 8;
    public static final long BYTES_PER_GRID_CHUNK = 300L * 1024L;

    public static volatile boolean enabled = false;
    public static volatile int batchSizeBlocks = DEFAULT_BATCH_SIZE;
    public static volatile int threads = 0;
    public static volatile boolean resumeAfterRestart = true;
    public static volatile boolean parallelSteps = true;
    public static volatile String parallelFeatures = "auto";
    public static volatile boolean releaseMemoryEachBatch = true;
    public static volatile boolean skipExistingChunks = true;
    public static volatile String depth = "full";
    public static volatile String terrainPipeline = "auto";

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "world_pregen",
        PregenConfig::load,
        () -> {
            loaded = false;
            load();
        },
        PregenConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private PregenConfig() {
    }

    public static boolean isMoonriseLoaded() {
        try {
            return FabricLoader.getInstance().isModLoaded("moonrise");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isC2meLoaded() {
        try {
            return FabricLoader.getInstance().isModLoaded("c2me");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int effectiveThreads() {
        int cpus = Math.clamp(Runtime.getRuntime().availableProcessors(), 1, MAX_THREADS);
        return threads <= 0 ? cpus : Math.clamp(threads, 1, MAX_THREADS);
    }

    public static long heapForBatch(int sizeBlocks) {
        long side = (sizeBlocks + 15L) / 16L + 2L * PADDING;
        return side * side * BYTES_PER_GRID_CHUNK;
    }

    public static boolean overlapFits(int sizeBlocks, long freeHeap) {
        return 2L * heapForBatch(sizeBlocks) <= freeHeap;
    }

    public static int fitBatchToHeap(int configured, long freeHeap) {
        int batch = Math.clamp(configured, MIN_BATCH_SIZE, MAX_BATCH_SIZE);
        while (batch > MIN_BATCH_SIZE && heapForBatch(batch) > freeHeap) {
            batch = Math.max(MIN_BATCH_SIZE, batch * 3 / 4);
        }
        return batch;
    }

    public static long freeHeapBytes() {
        long inUse = 0L;
        boolean collected = false;
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() != MemoryType.HEAP) {
                continue;
            }
            MemoryUsage afterGc = pool.getCollectionUsage();
            if (afterGc != null) {
                inUse += afterGc.getUsed();
                collected = true;
            }
        }
        Runtime rt = Runtime.getRuntime();
        if (!collected) {
            inUse = rt.totalMemory() - rt.freeMemory();
        }
        return Math.max(0L, rt.maxMemory() - inUse);
    }

    public static TerrainPipeline parsedPipeline() {
        return switch (terrainPipeline) {
            case "fused" -> TerrainPipeline.FUSED;
            case "vanilla" -> TerrainPipeline.VANILLA;
            default -> TerrainPipeline.AUTO;
        };
    }

    public static Depth parsedDepth() {
        return switch (depth) {
            case "features" -> Depth.FEATURES;
            case "terrain" -> Depth.TERRAIN;
            default -> Depth.FULL;
        };
    }

    public static boolean alwaysParallelFeatures() {
        return "always".equals(parallelFeatures);
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("world_pregen.json");
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path path = file();
        if (!Files.exists(path)) {
            save();
            return;
        }
        try {
            JsonObject obj = ConfigIO.readObject(path);
            enabled = ConfigIO.getBool(obj, "enabled", false);
            batchSizeBlocks = ConfigIO.getIntClamped(obj, "batchSizeBlocks", DEFAULT_BATCH_SIZE, MIN_BATCH_SIZE, MAX_BATCH_SIZE);
            threads = ConfigIO.getIntClamped(obj, "threads", 0, 0, MAX_THREADS);
            resumeAfterRestart = ConfigIO.getBool(obj, "resumeAfterRestart", true);
            parallelSteps = ConfigIO.getBool(obj, "parallelSteps", true);
            parallelFeatures = ConfigIO.getChoice(obj, "parallelFeatures", "auto", "auto", "always");
            releaseMemoryEachBatch = ConfigIO.getBool(obj, "releaseMemoryEachBatch", true);
            skipExistingChunks = ConfigIO.getBool(obj, "skipExistingChunks", true);
            depth = ConfigIO.getChoice(obj, "depth", "full", "full", "features", "terrain");
            terrainPipeline = ConfigIO.getChoice(obj, "terrainPipeline", "auto", "auto", "fused", "vanilla");
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading world_pregen.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("batchSizeBlocks", Math.clamp(batchSizeBlocks, MIN_BATCH_SIZE, MAX_BATCH_SIZE));
        obj.addProperty("threads", Math.clamp(threads, 0, MAX_THREADS));
        obj.addProperty("resumeAfterRestart", resumeAfterRestart);
        obj.addProperty("parallelSteps", parallelSteps);
        obj.addProperty("parallelFeatures", parallelFeatures);
        obj.addProperty("releaseMemoryEachBatch", releaseMemoryEachBatch);
        obj.addProperty("skipExistingChunks", skipExistingChunks);
        obj.addProperty("depth", depth);
        obj.addProperty("terrainPipeline", terrainPipeline);
        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = false;
        batchSizeBlocks = DEFAULT_BATCH_SIZE;
        threads = 0;
        resumeAfterRestart = true;
        parallelSteps = true;
        parallelFeatures = "auto";
        releaseMemoryEachBatch = true;
        skipExistingChunks = true;
        depth = "full";
        terrainPipeline = "auto";
    }
}
