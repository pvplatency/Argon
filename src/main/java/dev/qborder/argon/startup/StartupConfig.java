package dev.qborder.argon.startup;

import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class StartupConfig {
    private static final Path CONFIG_FILE = ArgonPaths.SETTINGS.resolve("startup.json");

    public static volatile boolean enabled = true;
    public static volatile boolean dedicatedReloadPool = true;
    public static volatile boolean resourceLookupCache = true;
    public static volatile boolean fastStateLookup = true;
    public static volatile boolean showStartupTime = true;

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "startup",
        StartupConfig::load,
        () -> {
            loaded = false;
            load();
        },
        StartupConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

    private StartupConfig() {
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
                dedicatedReloadPool = data.dedicatedReloadPool;
                resourceLookupCache = data.resourceLookupCache;
                fastStateLookup = data.fastStateLookup;
                showStartupTime = data.showStartupTime;
            }
            dirty = false;
        } catch (IOException | RuntimeException e) {
            ArgonLog.warn("failed reading startup.json, using defaults: {}", e.getMessage());
        }
    }

    public static synchronized void save() {
        Data data = new Data();
        data.enabled = enabled;
        data.dedicatedReloadPool = dedicatedReloadPool;
        data.resourceLookupCache = resourceLookupCache;
        data.fastStateLookup = fastStateLookup;
        data.showStartupTime = showStartupTime;
        if (ConfigIO.writeJson(CONFIG_FILE, data)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = true;
        dedicatedReloadPool = true;
        resourceLookupCache = true;
        fastStateLookup = true;
        showStartupTime = true;
    }

    public static boolean isDedicatedReloadPoolActive() {
        return enabled && dedicatedReloadPool;
    }

    public static boolean isResourceLookupCacheActive() {
        return enabled && resourceLookupCache;
    }

    public static boolean isFastStateLookupActive() {
        return enabled && fastStateLookup;
    }

    public static boolean isShowStartupTimeActive() {
        return enabled && showStartupTime;
    }

    private static final class Data {
        boolean enabled = true;
        boolean dedicatedReloadPool = true;
        boolean resourceLookupCache = true;
        boolean fastStateLookup = true;
        boolean showStartupTime = true;
    }
}
