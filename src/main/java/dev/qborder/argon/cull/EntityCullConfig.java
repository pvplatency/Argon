package dev.qborder.argon.cull;

import com.google.gson.JsonObject;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.nio.file.Files;
import java.nio.file.Path;

public final class EntityCullConfig {
    public static volatile boolean enabled = true;
    public static volatile int maxRange = 96;
    public static volatile int maxTestsPerFrame = 24;
    public static volatile int refreshMs = 120;
    public static volatile boolean skipNamed = true;

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "entity_culling",
        EntityCullConfig::load,
        () -> {
            loaded = false;
            load();
            EntityCuller.clear();
        },
        EntityCullConfig::save,
        () -> {
            resetDefaults();
            EntityCuller.clear();
            dirty = true;
        },
        () -> dirty
    );

    private EntityCullConfig() {
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("entity_culling.json");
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
            enabled = ConfigIO.getBool(obj, "enabled", true);
            maxRange = ConfigIO.getIntClamped(obj, "maxRange", 96, 16, 256);
            maxTestsPerFrame = ConfigIO.getIntClamped(obj, "maxTestsPerFrame", 24, 4, 128);
            refreshMs = ConfigIO.getIntClamped(obj, "refreshMs", 120, 40, 1000);
            skipNamed = ConfigIO.getBool(obj, "skipNamed", true);
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading entity_culling.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("maxRange", Math.clamp(maxRange, 16, 256));
        obj.addProperty("maxTestsPerFrame", Math.clamp(maxTestsPerFrame, 4, 128));
        obj.addProperty("refreshMs", Math.clamp(refreshMs, 40, 1000));
        obj.addProperty("skipNamed", skipNamed);
        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = true;
        maxRange = 96;
        maxTestsPerFrame = 24;
        refreshMs = 120;
        skipNamed = true;
    }
}
