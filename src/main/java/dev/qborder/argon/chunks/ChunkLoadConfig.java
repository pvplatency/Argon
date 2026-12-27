package dev.qborder.argon.chunks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class ChunkLoadConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static volatile boolean enabled = true;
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

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = new ConfigRegistry.Module() {
        @Override
        public String id() {
            return "chunk_loading";
        }

        @Override
        public void load() {
            ChunkLoadConfig.load();
        }

        @Override
        public void reload() {
            loaded = false;
            ChunkLoadConfig.load();
        }

        @Override
        public void save() {
            ChunkLoadConfig.save();
        }

        @Override
        public void resetDefaults() {
            ChunkLoadConfig.resetDefaults();
            dirty = true;
        }

        @Override
        public boolean isDirty() {
            return dirty;
        }
    };

    private ChunkLoadConfig() {
    }

    public static float startChunks() {
        return enabled ? clamp(startChunksPerTick, 9, 256) : 9.0F;
    }

    public static float maxChunks() {
        return enabled ? clamp(maxChunksPerTick, 16, 256) : 64.0F;
    }

    public static float minAfterAck() {
        return enabled ? (compatibilityMode ? 9.0F : clamp(minChunksAfterAck, 9, 256)) : 9.0F;
    }

    public static int unackBatches() {
        return enabled ? clamp(initialUnackBatches, 1, 16) : 1;
    }

    public static int sendPasses() {
        return enabled && !compatibilityMode ? clamp(chunkSendPasses, 1, 8) : 1;
    }

    public static int distancePasses() {
        return enabled && !compatibilityMode ? clamp(distanceManagerPasses, 1, 8) : 1;
    }

    public static float minBoosted() {
        return enabled ? clamp(minBoostedChunks, 0, 256) : 0.0F;
    }

    public static float clientMultiplier() {
        return enabled ? clamp(clientBoostPercent, 100, 500) / 100.0F : 1.0F;
    }

    public static boolean shouldSkipLightWait() {
        return enabled && !compatibilityMode && skipLightWait;
    }

    public static boolean shouldSkipSendSync() {
        return enabled && !compatibilityMode && skipSendSync;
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
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            enabled = getBool(obj, "enabled", true);
            networkAdaptation = getBool(obj, "networkAdaptation", true);
            fairShare = getBool(obj, "fairShare", true);
            chunkPriority = getBool(obj, "chunkPriority", true);
            skipLightWait = getBool(obj, "skipLightWait", false);
            skipSendSync = getBool(obj, "skipSendSync", false);
            compatibilityMode = getBool(obj, "compatibilityMode", false);
            startChunksPerTick = clamp(getInt(obj, "startChunksPerTick", 32), 9, 256);
            maxChunksPerTick = clamp(getInt(obj, "maxChunksPerTick", 128), 16, 256);
            minChunksAfterAck = clamp(getInt(obj, "minChunksAfterAck", 24), 9, 256);
            initialUnackBatches = clamp(getInt(obj, "initialUnackBatches", 8), 1, 16);
            chunkSendPasses = clamp(getInt(obj, "chunkSendPasses", 3), 1, 8);
            distanceManagerPasses = clamp(getInt(obj, "distanceManagerPasses", 3), 1, 8);
            minBoostedChunks = clamp(getInt(obj, "minBoostedChunks", 32), 0, 256);
            clientBoostPercent = clamp(getInt(obj, "clientBoostPercent", 300), 100, 500);
            lanPingThresholdMs = clamp(getInt(obj, "lanPingThresholdMs", 30), 1, 500);
            highPingThresholdMs = clamp(getInt(obj, "highPingThresholdMs", 150), 50, 2000);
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
        obj.addProperty("startChunksPerTick", clamp(startChunksPerTick, 9, 256));
        obj.addProperty("maxChunksPerTick", clamp(maxChunksPerTick, 16, 256));
        obj.addProperty("minChunksAfterAck", clamp(minChunksAfterAck, 9, 256));
        obj.addProperty("initialUnackBatches", clamp(initialUnackBatches, 1, 16));
        obj.addProperty("chunkSendPasses", clamp(chunkSendPasses, 1, 8));
        obj.addProperty("distanceManagerPasses", clamp(distanceManagerPasses, 1, 8));
        obj.addProperty("minBoostedChunks", clamp(minBoostedChunks, 0, 256));
        obj.addProperty("clientBoostPercent", clamp(clientBoostPercent, 100, 500));
        obj.addProperty("lanPingThresholdMs", clamp(lanPingThresholdMs, 1, 500));
        obj.addProperty("highPingThresholdMs", clamp(highPingThresholdMs, 50, 2000));

        Path path = file();
        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(obj), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException ignored) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
        } catch (IOException e) {
            ArgonLog.warn("failed saving chunk_loading.json ({})", e.getMessage());
        }
    }

    public static void resetDefaults() {
        enabled = true;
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
    }

    private static boolean getBool(JsonObject obj, String key, boolean fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsBoolean() : fallback;
    }

    private static int getInt(JsonObject obj, String key, int fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsInt() : fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
