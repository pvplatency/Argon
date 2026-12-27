package dev.qborder.argon.text;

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

public final class TextConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static volatile boolean enabled = true;
    public static volatile boolean stringQuads = true;
    public static volatile boolean bakedVariants = true;

    private static boolean loaded = false;
    private static boolean dirty = false;

    public static final ConfigRegistry.Module MODULE = new ConfigRegistry.Module() {
        @Override
        public String id() {
            return "text";
        }

        @Override
        public void load() {
            TextConfig.load();
        }

        @Override
        public void reload() {
            loaded = false;
            TextConfig.load();
        }

        @Override
        public void save() {
            TextConfig.save();
        }

        @Override
        public void resetDefaults() {
            TextConfig.resetDefaults();
            dirty = true;
        }

        @Override
        public boolean isDirty() {
            return dirty;
        }
    };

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
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            enabled = getBool(obj, "enabled", true);
            stringQuads = getBool(obj, "stringQuads", true);
            bakedVariants = getBool(obj, "bakedVariants", true);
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
            ArgonLog.warn("failed saving text.json ({})", e.getMessage());
        }
    }

    public static void resetDefaults() {
        enabled = true;
        stringQuads = true;
        bakedVariants = true;
    }

    private static boolean getBool(JsonObject obj, String key, boolean fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsBoolean() : fallback;
    }
}
