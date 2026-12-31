package dev.qborder.argon.item;

import com.google.gson.JsonObject;
import dev.qborder.argon.blockentity.compat.ModCompat;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ItemRenderConfig {
    public static volatile boolean enabled = false;
    public static volatile boolean droppedFastPath = true;
    public static volatile boolean tumblingDrops = false;
    public static volatile boolean skipVisibilityChecks = true;
    public static volatile double budgetMs = 2.0;
    public static volatile boolean disableWithShaders = true;

    private static boolean loaded = false;
    private static boolean dirty = false;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "item_rendering",
        ItemRenderConfig::load,
        () -> {
            loaded = false;
            load();
        },
        ItemRenderConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private ItemRenderConfig() {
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

    public static boolean isDroppedFastPathActive() {
        return isActive() && droppedFastPath && !ItemModCompat.isDroppedOverrideActive();
    }

    public static void markDirty() {
        dirty = true;
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("item_rendering.json");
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
            droppedFastPath = ConfigIO.getBool(obj, "droppedFastPath", true);
            tumblingDrops = ConfigIO.getBool(obj, "tumblingDrops", false);
            skipVisibilityChecks = ConfigIO.getBool(obj, "skipVisibilityChecks", true);
            budgetMs = readDoubleClamped(obj, "budgetMs", 2.0, 0.0, 20.0);
            disableWithShaders = ConfigIO.getBool(obj, "disableWithShaders", true);
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading item_rendering.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("droppedFastPath", droppedFastPath);
        obj.addProperty("tumblingDrops", tumblingDrops);
        obj.addProperty("skipVisibilityChecks", skipVisibilityChecks);
        obj.addProperty("budgetMs", Math.clamp(budgetMs, 0.0, 20.0));
        obj.addProperty("disableWithShaders", disableWithShaders);

        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = false;
        droppedFastPath = true;
        tumblingDrops = false;
        skipVisibilityChecks = true;
        budgetMs = 2.0;
        disableWithShaders = true;
    }

    private static double readDoubleClamped(JsonObject obj, String key, double def, double min, double max) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return def;
        }
        try {
            return Math.clamp(obj.get(key).getAsDouble(), min, max);
        } catch (RuntimeException ignored) {
            return def;
        }
    }
}
