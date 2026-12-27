package dev.qborder.argon.pack;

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

public final class PackConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_FILE = ArgonPaths.SETTINGS.resolve("resource_packs.json");

    public static volatile boolean enabled = true;
    public static volatile boolean zipIndex = true;
    public static volatile boolean fastFonts = true;
    public static volatile boolean parallelMipmaps = true;
    public static volatile boolean skipLoadingFade = true;
    public static volatile boolean keepSelectedPacks = true;

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = new ConfigRegistry.Module() {
        @Override
        public String id() {
            return "resource_packs";
        }

        @Override
        public void load() {
            PackConfig.load();
        }

        @Override
        public void reload() {
            loaded = false;
            PackConfig.load();
        }

        @Override
        public void save() {
            PackConfig.save();
        }

        @Override
        public void resetDefaults() {
            PackConfig.resetDefaults();
            dirty = true;
        }

        @Override
        public boolean isDirty() {
            return dirty;
        }
    };

    private PackConfig() {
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
                zipIndex = data.zipIndex;
                fastFonts = data.fastFonts;
                parallelMipmaps = data.parallelMipmaps;
                skipLoadingFade = data.skipLoadingFade;
                keepSelectedPacks = data.keepSelectedPacks;
            }
            dirty = false;
        } catch (IOException | RuntimeException e) {
            ArgonLog.warn("failed reading resource_packs.json, using defaults: {}", e.getMessage());
        }
    }

    public static synchronized void save() {
        Data data = new Data();
        data.enabled = enabled;
        data.zipIndex = zipIndex;
        data.fastFonts = fastFonts;
        data.parallelMipmaps = parallelMipmaps;
        data.skipLoadingFade = skipLoadingFade;
        data.keepSelectedPacks = keepSelectedPacks;
        try {
            Files.createDirectories(CONFIG_FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            dirty = false;
        } catch (IOException e) {
            ArgonLog.warn("failed saving resource_packs.json: {}", e.getMessage());
        }
    }

    public static void resetDefaults() {
        enabled = true;
        zipIndex = true;
        fastFonts = true;
        parallelMipmaps = true;
        skipLoadingFade = true;
        keepSelectedPacks = true;
    }

    public static boolean isZipIndexActive() {
        return enabled && zipIndex;
    }

    public static boolean isFastFontsActive() {
        return enabled && fastFonts;
    }

    public static boolean isParallelMipmapsActive() {
        return enabled && parallelMipmaps;
    }

    public static boolean isSkipLoadingFadeActive() {
        return enabled && skipLoadingFade;
    }

    public static boolean isKeepSelectedPacksActive() {
        return enabled && keepSelectedPacks;
    }

    private static final class Data {
        boolean enabled = true;
        boolean zipIndex = true;
        boolean fastFonts = true;
        boolean parallelMipmaps = true;
        boolean skipLoadingFade = true;
        boolean keepSelectedPacks = true;
    }
}
