package dev.qborder.argon.locator;

import com.google.gson.JsonObject;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LocatorConfig {
    private static final int DEFAULT_MAX_ACTIVE = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));

    public static volatile boolean enabled = true;
    public static volatile boolean enderEyes = true;
    public static volatile boolean explorationMaps = true;
    public static volatile boolean dolphinTreasure = true;
    public static volatile boolean locateCommand = true;
    public static volatile boolean locateBiomeCommand = true;
    public static volatile boolean removeInvalidOffer = false;
    public static volatile int maxActive = DEFAULT_MAX_ACTIVE;
    public static volatile int maxQueued = 128;
    public static volatile int biomeSearchRadius = 6400;

    private static boolean loaded = false;
    private static boolean dirty = false;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "locator",
        LocatorConfig::load,
        () -> {
            loaded = false;
            load();
        },
        LocatorConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private LocatorConfig() {
    }

    public static boolean isActive() {
        return enabled;
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("locator.json");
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
            enderEyes = ConfigIO.getBool(obj, "enderEyes", true);
            explorationMaps = ConfigIO.getBool(obj, "explorationMaps", true);
            dolphinTreasure = ConfigIO.getBool(obj, "dolphinTreasure", true);
            locateCommand = ConfigIO.getBool(obj, "locateCommand", true);
            locateBiomeCommand = ConfigIO.getBool(obj, "locateBiomeCommand", true);
            removeInvalidOffer = ConfigIO.getBool(obj, "removeInvalidOffer", false);
            maxActive = ConfigIO.getIntClamped(obj, "maxActive", DEFAULT_MAX_ACTIVE, 1, 32);
            maxQueued = ConfigIO.getIntClamped(obj, "maxQueued", 128, 0, 256);
            biomeSearchRadius = ConfigIO.getIntClamped(obj, "biomeSearchRadius", 6400, 1600, 12800);
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading locator.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("enderEyes", enderEyes);
        obj.addProperty("explorationMaps", explorationMaps);
        obj.addProperty("dolphinTreasure", dolphinTreasure);
        obj.addProperty("locateCommand", locateCommand);
        obj.addProperty("locateBiomeCommand", locateBiomeCommand);
        obj.addProperty("removeInvalidOffer", removeInvalidOffer);
        obj.addProperty("maxActive", Math.clamp(maxActive, 1, 32));
        obj.addProperty("maxQueued", Math.clamp(maxQueued, 0, 256));
        obj.addProperty("biomeSearchRadius", Math.clamp(biomeSearchRadius, 1600, 12800));

        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
        StructureLocator.applyLimits();
    }

    public static void resetDefaults() {
        enabled = true;
        enderEyes = true;
        explorationMaps = true;
        dolphinTreasure = true;
        locateCommand = true;
        locateBiomeCommand = true;
        removeInvalidOffer = false;
        maxActive = DEFAULT_MAX_ACTIVE;
        maxQueued = 128;
        biomeSearchRadius = 6400;
    }
}
