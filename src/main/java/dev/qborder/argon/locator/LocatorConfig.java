package dev.qborder.argon.locator;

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

public final class LocatorConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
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

    public static final ConfigRegistry.Module MODULE = new ConfigRegistry.Module() {
        @Override
        public String id() {
            return "locator";
        }

        @Override
        public void load() {
            LocatorConfig.load();
        }

        @Override
        public void reload() {
            loaded = false;
            LocatorConfig.load();
        }

        @Override
        public void save() {
            LocatorConfig.save();
        }

        @Override
        public void resetDefaults() {
            LocatorConfig.resetDefaults();
            dirty = true;
        }

        @Override
        public boolean isDirty() {
            return dirty;
        }
    };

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
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            enabled = getBool(obj, "enabled", true);
            enderEyes = getBool(obj, "enderEyes", true);
            explorationMaps = getBool(obj, "explorationMaps", true);
            dolphinTreasure = getBool(obj, "dolphinTreasure", true);
            locateCommand = getBool(obj, "locateCommand", true);
            locateBiomeCommand = getBool(obj, "locateBiomeCommand", true);
            removeInvalidOffer = getBool(obj, "removeInvalidOffer", false);
            maxActive = clamp(getInt(obj, "maxActive", DEFAULT_MAX_ACTIVE), 1, 32);
            maxQueued = clamp(getInt(obj, "maxQueued", 128), 0, 256);
            biomeSearchRadius = clamp(getInt(obj, "biomeSearchRadius", 6400), 1600, 12800);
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
        obj.addProperty("maxActive", clamp(maxActive, 1, 32));
        obj.addProperty("maxQueued", clamp(maxQueued, 0, 256));
        obj.addProperty("biomeSearchRadius", clamp(biomeSearchRadius, 1600, 12800));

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
            ArgonLog.warn("failed saving locator.json ({})", e.getMessage());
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
