package dev.qborder.argon.chunks;

import com.google.gson.JsonObject;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import dev.qborder.argon.chunks.engine.ChunkEngine;
import dev.qborder.argon.chunks.engine.CpuTopology;
import dev.qborder.argon.chunks.engine.FrameGuard;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

public final class ChunkLoadConfig {

    public static volatile boolean enabled = false;
    public static volatile boolean networkAdaptation = true;
    public static volatile boolean fairShare = true;
    public static volatile boolean chunkPriority = true;
    public static volatile boolean skipLightWait = false;
    public static volatile boolean skipSendSync = false;
    public static volatile boolean compatibilityMode = false;

    public static volatile int startChunksPerTick = 32;
    public static volatile int maxChunksPerTick = 128;
    public static volatile int minChunksAfterAck = 24;
    public static volatile int initialUnackBatches = 8;
    public static volatile int chunkSendPasses = 3;
    public static volatile int distanceManagerPasses = 3;
    public static volatile int minBoostedChunks = 32;
    public static volatile int clientBoostPercent = 300;
    public static volatile int lanPingThresholdMs = 30;
    public static volatile int highPingThresholdMs = 150;

    public static volatile int configuredWorkers = 0;
    public static volatile int activeWorkers = defaultWorkers();
    public static volatile boolean parallelStatusTasks = true;
    public static volatile boolean fastNoise = true;
    public static volatile boolean fastDensityCompiler = true;
    public static volatile boolean fastSurfaceRules = true;
    public static volatile boolean fastLighting = true;
    public static volatile boolean velocityConeScheduler = true;
    public static volatile boolean adaptiveGovernor = true;
    public static volatile boolean fastAsyncSaving = true;
    public static volatile boolean fastChunkEncoder = true;
    public static volatile int compressionLevel = 1;
    public static volatile boolean idleAutosave = true;
    public static volatile boolean unloadUnusedPoi = true;
    public static volatile boolean preferPCores = true;
    public static volatile boolean clientPacing = true;
    public static volatile int chunkSendSpeed = 100;

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "chunk_loading",
        ChunkLoadConfig::load,
        () -> {
            loaded = false;
            load();
            applyRuntime();
        },
        ChunkLoadConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private ChunkLoadConfig() {
    }

    public static boolean isClientEnv() {
        try {
            return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean isLodModLoaded() {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            return loader.isModLoaded("distanthorizons") || loader.isModLoaded("voxy");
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

    public static boolean isLightingModLoaded() {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            return loader.isModLoaded("scalablelux") || loader.isModLoaded("starlight");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int defaultWorkers() {
        int cpus = Runtime.getRuntime().availableProcessors();
        int byCpu;
        if (cpus <= 2) {
            byCpu = 1;
        } else if (cpus <= 8) {
            byCpu = cpus - Math.max(1, cpus / 4);
        } else {
            int reserved = cpus <= 24 ? 4 : Math.max(4, Math.min(12, cpus / 10));
            byCpu = Math.min(256, Math.max(8, cpus - reserved));
        }
        long maxHeapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L);
        int byHeap = maxHeapMb <= 2560L
            ? (int) Math.max(1L, Math.min(3L, Math.max(0L, maxHeapMb - 1024L) / 350L))
            : (int) Math.max(1L, Math.min(256L, maxHeapMb / 220L));
        int result = Math.max(1, Math.min(byCpu, byHeap));
        if (isClientEnv()) {
            int byClientCpu;
            if (maxHeapMb <= 4608L) {
                byClientCpu = Math.max(2, Math.min(4, cpus / 4));
            } else if (cpus >= 16) {
                int eCoreCount = CpuTopology.get().eCoreCount();
                byClientCpu = Math.max(cpus / 3, Math.min(10, eCoreCount));
            } else {
                byClientCpu = Math.max(2, cpus / 3);
            }
            int clientWorkers = Math.min(result, byClientCpu);
            return isLodModLoaded() ? Math.max(1, clientWorkers - 2) : clientWorkers;
        }
        return result;
    }

    public static void setConfiguredWorkers(int count) {
        int clamped = Math.clamp(count, 0, 256);
        configuredWorkers = clamped;
        activeWorkers = clamped == 0 ? defaultWorkers() : clamped;
        dirty = true;
    }

    public static int effectiveMaxConcurrentDispatches() {
        int w = Math.max(1, activeWorkers);
        return Math.clamp(w * 4, 4, 2048);
    }

    public static void applyRuntime() {
        activeWorkers = configuredWorkers == 0 ? defaultWorkers() : Math.clamp(configuredWorkers, 1, 256);
        ChunkEngine.get().workerPool().setParallelism(activeWorkers);
        if (enabled && adaptiveGovernor && !isC2meLoaded()) {
            FrameGuard.get().start(activeWorkers, msg -> ArgonLog.dev("{}", msg));
        } else {
            FrameGuard.get().stop();
        }
    }

    public static float startChunks() {
        return enabled ? Math.clamp(startChunksPerTick, 9, 256) : 9.0F;
    }

    public static float maxChunks() {
        return enabled ? Math.clamp(maxChunksPerTick, 16, 256) : 64.0F;
    }

    public static float minAfterAck() {
        return enabled ? (compatibilityMode ? 9.0F : Math.clamp(minChunksAfterAck, 9, 256)) : 9.0F;
    }

    public static int unackBatches() {
        return enabled ? Math.clamp(initialUnackBatches, 1, 16) : 1;
    }

    public static int sendPasses() {
        return enabled && !compatibilityMode ? Math.clamp(chunkSendPasses, 1, 8) : 1;
    }

    public static int distancePasses() {
        return enabled && !compatibilityMode ? Math.clamp(distanceManagerPasses, 1, 8) : 1;
    }

    public static float minBoosted() {
        return enabled ? Math.clamp(minBoostedChunks, 0, 256) : 0.0F;
    }

    public static float clientMultiplier() {
        return enabled ? Math.clamp(clientBoostPercent, 100, 500) / 100.0F : 1.0F;
    }

    public static boolean shouldSkipLightWait() {
        return enabled && !compatibilityMode && skipLightWait;
    }

    public static boolean shouldSkipSendSync() {
        return enabled && !compatibilityMode && skipSendSync;
    }

    public static boolean engineActive() {
        return enabled && !compatibilityMode && !isC2meLoaded();
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("chunk_loading.json");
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
            networkAdaptation = ConfigIO.getBool(obj, "networkAdaptation", true);
            fairShare = ConfigIO.getBool(obj, "fairShare", true);
            chunkPriority = ConfigIO.getBool(obj, "chunkPriority", true);
            skipLightWait = ConfigIO.getBool(obj, "skipLightWait", false);
            skipSendSync = ConfigIO.getBool(obj, "skipSendSync", false);
            compatibilityMode = ConfigIO.getBool(obj, "compatibilityMode", false);
            startChunksPerTick = ConfigIO.getIntClamped(obj, "startChunksPerTick", 32, 9, 256);
            maxChunksPerTick = ConfigIO.getIntClamped(obj, "maxChunksPerTick", 128, 16, 256);
            minChunksAfterAck = ConfigIO.getIntClamped(obj, "minChunksAfterAck", 24, 9, 256);
            initialUnackBatches = ConfigIO.getIntClamped(obj, "initialUnackBatches", 8, 1, 16);
            chunkSendPasses = ConfigIO.getIntClamped(obj, "chunkSendPasses", 3, 1, 8);
            distanceManagerPasses = ConfigIO.getIntClamped(obj, "distanceManagerPasses", 3, 1, 8);
            minBoostedChunks = ConfigIO.getIntClamped(obj, "minBoostedChunks", 32, 0, 256);
            clientBoostPercent = ConfigIO.getIntClamped(obj, "clientBoostPercent", 300, 100, 500);
            lanPingThresholdMs = ConfigIO.getIntClamped(obj, "lanPingThresholdMs", 30, 1, 500);
            highPingThresholdMs = ConfigIO.getIntClamped(obj, "highPingThresholdMs", 150, 50, 2000);

            configuredWorkers = ConfigIO.getIntClamped(obj, "worldgenWorkers", 0, 0, 256);
            activeWorkers = configuredWorkers == 0 ? defaultWorkers() : configuredWorkers;
            parallelStatusTasks = ConfigIO.getBool(obj, "parallelStatusTasks", true);
            fastNoise = ConfigIO.getBool(obj, "fastNoise", true);
            fastDensityCompiler = ConfigIO.getBool(obj, "fastDensityCompiler", true);
            fastSurfaceRules = ConfigIO.getBool(obj, "fastSurfaceRules", true);
            fastLighting = ConfigIO.getBool(obj, "fastLighting", true);
            velocityConeScheduler = ConfigIO.getBool(obj, "velocityConeScheduler", true);
            adaptiveGovernor = ConfigIO.getBool(obj, "adaptiveGovernor", true);
            fastAsyncSaving = ConfigIO.getBool(obj, "fastAsyncSaving", true);
            fastChunkEncoder = ConfigIO.getBool(obj, "fastChunkEncoder", true);
            compressionLevel = ConfigIO.getIntClamped(obj, "compressionLevel", 1, 1, 9);
            idleAutosave = ConfigIO.getBool(obj, "idleAutosave", true);
            unloadUnusedPoi = ConfigIO.getBool(obj, "unloadUnusedPoi", true);
            preferPCores = ConfigIO.getBool(obj, "preferPCores", true);
            clientPacing = ConfigIO.getBool(obj, "clientPacing", true);
            chunkSendSpeed = ConfigIO.getIntClamped(obj, "chunkSendSpeed", 100, 50, 200);
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading chunk_loading.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("networkAdaptation", networkAdaptation);
        obj.addProperty("fairShare", fairShare);
        obj.addProperty("chunkPriority", chunkPriority);
        obj.addProperty("skipLightWait", skipLightWait);
        obj.addProperty("skipSendSync", skipSendSync);
        obj.addProperty("compatibilityMode", compatibilityMode);
        obj.addProperty("startChunksPerTick", Math.clamp(startChunksPerTick, 9, 256));
        obj.addProperty("maxChunksPerTick", Math.clamp(maxChunksPerTick, 16, 256));
        obj.addProperty("minChunksAfterAck", Math.clamp(minChunksAfterAck, 9, 256));
        obj.addProperty("initialUnackBatches", Math.clamp(initialUnackBatches, 1, 16));
        obj.addProperty("chunkSendPasses", Math.clamp(chunkSendPasses, 1, 8));
        obj.addProperty("distanceManagerPasses", Math.clamp(distanceManagerPasses, 1, 8));
        obj.addProperty("minBoostedChunks", Math.clamp(minBoostedChunks, 0, 256));
        obj.addProperty("clientBoostPercent", Math.clamp(clientBoostPercent, 100, 500));
        obj.addProperty("lanPingThresholdMs", Math.clamp(lanPingThresholdMs, 1, 500));
        obj.addProperty("highPingThresholdMs", Math.clamp(highPingThresholdMs, 50, 2000));

        obj.addProperty("worldgenWorkers", Math.clamp(configuredWorkers, 0, 256));
        obj.addProperty("parallelStatusTasks", parallelStatusTasks);
        obj.addProperty("fastNoise", fastNoise);
        obj.addProperty("fastDensityCompiler", fastDensityCompiler);
        obj.addProperty("fastSurfaceRules", fastSurfaceRules);
        obj.addProperty("fastLighting", fastLighting);
        obj.addProperty("velocityConeScheduler", velocityConeScheduler);
        obj.addProperty("adaptiveGovernor", adaptiveGovernor);
        obj.addProperty("fastAsyncSaving", fastAsyncSaving);
        obj.addProperty("fastChunkEncoder", fastChunkEncoder);
        obj.addProperty("compressionLevel", Math.clamp(compressionLevel, 1, 9));
        obj.addProperty("idleAutosave", idleAutosave);
        obj.addProperty("unloadUnusedPoi", unloadUnusedPoi);
        obj.addProperty("preferPCores", preferPCores);
        obj.addProperty("clientPacing", clientPacing);
        obj.addProperty("chunkSendSpeed", Math.clamp(chunkSendSpeed, 50, 200));

        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = false;
        networkAdaptation = true;
        fairShare = true;
        chunkPriority = true;
        skipLightWait = false;
        skipSendSync = false;
        compatibilityMode = false;
        startChunksPerTick = 32;
        maxChunksPerTick = 128;
        minChunksAfterAck = 24;
        initialUnackBatches = 8;
        chunkSendPasses = 3;
        distanceManagerPasses = 3;
        minBoostedChunks = 32;
        clientBoostPercent = 300;
        lanPingThresholdMs = 30;
        highPingThresholdMs = 150;

        configuredWorkers = 0;
        activeWorkers = defaultWorkers();
        parallelStatusTasks = true;
        fastNoise = true;
        fastDensityCompiler = true;
        fastSurfaceRules = true;
        fastLighting = true;
        velocityConeScheduler = true;
        adaptiveGovernor = true;
        fastAsyncSaving = true;
        fastChunkEncoder = true;
        compressionLevel = 1;
        idleAutosave = true;
        unloadUnusedPoi = true;
        preferPCores = true;
        clientPacing = true;
        chunkSendSpeed = 100;
    }
}
