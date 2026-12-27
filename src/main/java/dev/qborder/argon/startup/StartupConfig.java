package dev.qborder.argon.startup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class StartupConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_FILE = ArgonPaths.SETTINGS.resolve("startup.json");

    public static volatile boolean enabled = true;
    public static volatile boolean dedicatedReloadPool = true;
    public static volatile boolean resourceLookupCache = true;
    public static volatile boolean fastStateLookup = true;
    public static volatile boolean showStartupTime = true;

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = new ConfigRegistry.Module() {
        @Override
        public String id() {
            return "startup";
        }

        @Override
        public void load() {
            StartupConfig.load();
        }

        @Override
        public void reload() {
            loaded = false;
            StartupConfig.load();
        }

        @Override
        public void save() {
            StartupConfig.save();
        }

        @Override
        public void resetDefaults() {
            StartupConfig.resetDefaults();
            dirty = true;
        }

        @Override
        public boolean isDirty() {
            return dirty;
        }
    };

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
            Data data = GSON.fromJson(reader, Data.class);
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
        try {
            Files.createDirectories(CONFIG_FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            dirty = false;
        } catch (IOException e) {
            ArgonLog.warn("failed saving startup.json: {}", e.getMessage());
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
