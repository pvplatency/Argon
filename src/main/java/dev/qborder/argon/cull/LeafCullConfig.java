package dev.qborder.argon.cull;

import com.google.gson.JsonObject;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class LeafCullConfig {
    private static final boolean MORE_CULLING_LOADED = FabricLoader.getInstance().isModLoaded("moreculling");

    public static volatile boolean enabled = true;
    public static volatile int depth = 2;
    public static volatile int randomRejection = 0;
    public static volatile boolean mangroveRoots = false;
    public static volatile boolean powderSnow = true;

    private static boolean loaded = false;
    private static boolean dirty = false;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "leaf_culling",
        LeafCullConfig::load,
        () -> {
            loaded = false;
            load();
        },
        LeafCullConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private LeafCullConfig() {
    }

    public static boolean isActive() {
        return enabled && !MORE_CULLING_LOADED;
    }

    public static boolean isMoreCullingLoaded() {
        return MORE_CULLING_LOADED;
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("leaf_culling.json");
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
            depth = ConfigIO.getIntClamped(obj, "depth", 2, 1, 4);
            randomRejection = ConfigIO.getIntClamped(obj, "randomRejection", 0, 0, 100);
            mangroveRoots = ConfigIO.getBool(obj, "mangroveRoots", false);
            powderSnow = ConfigIO.getBool(obj, "powderSnow", true);
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading leaf_culling.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("depth", Math.clamp(depth, 1, 4));
        obj.addProperty("randomRejection", Math.clamp(randomRejection, 0, 100));
        obj.addProperty("mangroveRoots", mangroveRoots);
        obj.addProperty("powderSnow", powderSnow);

        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = true;
        depth = 2;
        randomRejection = 0;
        mangroveRoots = false;
        powderSnow = true;
    }
}
