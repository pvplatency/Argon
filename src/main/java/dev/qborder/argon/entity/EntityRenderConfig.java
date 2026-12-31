package dev.qborder.argon.entity;

import com.google.gson.JsonObject;
import dev.qborder.argon.blockentity.compat.ModCompat;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.nio.file.Files;
import java.nio.file.Path;

public final class EntityRenderConfig {

    public static volatile boolean enabled = false;
    public static volatile int minBatchSize = 2;
    public static volatile boolean diskCache = true;
    public static volatile boolean disableWithShaders = true;
    public static volatile int maxBonesPerModel = 64;

    private static boolean loaded = false;
    private static boolean dirty = false;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "entity_rendering",
        EntityRenderConfig::load,
        () -> {
            loaded = false;
            load();
        },
        EntityRenderConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private EntityRenderConfig() {
    }

    public static boolean isActive() {
        if (!enabled) {
            return false;
        }
        if (ModCompat.isShadowPass()) {
            return false;
        }
        return !(disableWithShaders && ModCompat.isShaderPackInUse());
    }

    public static void markDirty() {
        dirty = true;
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("entity_rendering.json");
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
            minBatchSize = ConfigIO.getIntClamped(obj, "minBatchSize", 2, 2, 16);
            diskCache = ConfigIO.getBool(obj, "diskCache", true);
            disableWithShaders = ConfigIO.getBool(obj, "disableWithShaders", true);
            maxBonesPerModel = ConfigIO.getIntClamped(obj, "maxBonesPerModel", 64, 8, 256);
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading entity_rendering.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("minBatchSize", Math.clamp(minBatchSize, 2, 16));
        obj.addProperty("diskCache", diskCache);
        obj.addProperty("disableWithShaders", disableWithShaders);
        obj.addProperty("maxBonesPerModel", Math.clamp(maxBonesPerModel, 8, 256));

        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = false;
        minBatchSize = 2;
        diskCache = true;
        disableWithShaders = true;
        maxBonesPerModel = 64;
    }
}
