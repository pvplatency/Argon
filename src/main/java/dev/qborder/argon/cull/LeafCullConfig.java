package dev.qborder.argon.cull;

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
import net.fabricmc.loader.api.FabricLoader;

public final class LeafCullConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final boolean MORE_CULLING_LOADED = FabricLoader.getInstance().isModLoaded("moreculling");

    public static volatile boolean enabled = true;
    public static volatile int depth = 2;
    public static volatile int randomRejection = 0;
    public static volatile boolean mangroveRoots = false;
    public static volatile boolean powderSnow = true;

    private static boolean loaded = false;
    private static boolean dirty = false;

    public static final ConfigRegistry.Module MODULE = new ConfigRegistry.Module() {
        @Override
        public String id() {
            return "leaf_culling";
        }

        @Override
        public void load() {
            LeafCullConfig.load();
        }

        @Override
        public void reload() {
            loaded = false;
            LeafCullConfig.load();
        }

        @Override
        public void save() {
            LeafCullConfig.save();
        }

        @Override
        public void resetDefaults() {
            LeafCullConfig.resetDefaults();
            dirty = true;
        }

        @Override
        public boolean isDirty() {
            return dirty;
        }
    };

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
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            enabled = getBool(obj, "enabled", true);
            depth = clamp(getInt(obj, "depth", 2), 1, 4);
            randomRejection = clamp(getInt(obj, "randomRejection", 0), 0, 100);
            mangroveRoots = getBool(obj, "mangroveRoots", false);
            powderSnow = getBool(obj, "powderSnow", true);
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
        obj.addProperty("depth", clamp(depth, 1, 4));
        obj.addProperty("randomRejection", clamp(randomRejection, 0, 100));
        obj.addProperty("mangroveRoots", mangroveRoots);
        obj.addProperty("powderSnow", powderSnow);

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
            ArgonLog.warn("failed saving leaf_culling.json ({})", e.getMessage());
        }
    }

    public static void resetDefaults() {
        enabled = true;
        depth = 2;
        randomRejection = 0;
        mangroveRoots = false;
        powderSnow = true;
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
