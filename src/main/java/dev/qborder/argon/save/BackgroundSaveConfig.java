package dev.qborder.argon.save;

import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class BackgroundSaveConfig {
    private static final Path CONFIG_FILE = ArgonPaths.SETTINGS.resolve("background_saving.json");

    public static volatile boolean enabled = false;

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "background_saving",
        BackgroundSaveConfig::load,
        () -> {
            loaded = false;
            load();
        },
        BackgroundSaveConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private BackgroundSaveConfig() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!Files.exists(CONFIG_FILE)) {
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(CONFIG_FILE, StandardCharsets.UTF_8)) {
            Data data = ConfigIO.GSON.fromJson(reader, Data.class);
            if (data != null) {
                enabled = data.enabled;
            }
            dirty = false;
        } catch (IOException | RuntimeException e) {
            ArgonLog.warn("failed reading background_saving.json, using defaults: {}", e.getMessage());
        }
    }

    public static synchronized void save() {
        Data data = new Data();
        data.enabled = enabled;
        if (ConfigIO.writeJson(CONFIG_FILE, data)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = false;
    }

    private static final class Data {
        boolean enabled = false;
    }
}
