package dev.qborder.argon.text;

import com.google.gson.JsonObject;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.nio.file.Files;
import java.nio.file.Path;

public final class TextConfig {

    public static volatile boolean enabled = true;
    public static volatile boolean stringQuads = true;
    public static volatile boolean bakedVariants = true;

    private static boolean loaded = false;
    private static boolean dirty = false;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "text",
        TextConfig::load,
        () -> {
            loaded = false;
            load();
        },
        TextConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private TextConfig() {
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("text.json");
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
            stringQuads = ConfigIO.getBool(obj, "stringQuads", true);
            bakedVariants = ConfigIO.getBool(obj, "bakedVariants", true);
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading text.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("stringQuads", stringQuads);
        obj.addProperty("bakedVariants", bakedVariants);

        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = true;
        stringQuads = true;
        bakedVariants = true;
    }
}
