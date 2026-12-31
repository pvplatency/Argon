package dev.qborder.argon.logging;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class AsyncLogConfig {
    public static volatile boolean enabled = true;
    public static volatile int queueCapacity = 16384;
    public static volatile boolean redirectSysOut = false;
    public static volatile boolean filterEnabled = false;
    public static volatile boolean filterSysOut = false;
    public static volatile List<String> blockedLevels = Collections.emptyList();
    public static volatile List<String> blockedLoggers = Collections.emptyList();
    public static volatile List<String> blockedSubstrings = Collections.emptyList();
    public static volatile List<String> blockedRegexes = Collections.emptyList();

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "async_logging",
        AsyncLogConfig::load,
        () -> {
            loaded = false;
            load();
            AsyncLogEngine.refreshFilters();
        },
        AsyncLogConfig::save,
        () -> {
            resetDefaults();
            AsyncLogEngine.refreshFilters();
            dirty = true;
        },
        () -> dirty
    );

    private AsyncLogConfig() {
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("async_logging.json");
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
            queueCapacity = ConfigIO.getIntClamped(obj, "queueCapacity", 16384, 512, 131072);
            redirectSysOut = ConfigIO.getBool(obj, "redirectSysOut", false);
            filterEnabled = ConfigIO.getBool(obj, "filterEnabled", false);
            filterSysOut = ConfigIO.getBool(obj, "filterSysOut", false);
            blockedLevels = readStringList(obj, "blockedLevels");
            blockedLoggers = readStringList(obj, "blockedLoggers");
            blockedSubstrings = readStringList(obj, "blockedSubstrings");
            blockedRegexes = readStringList(obj, "blockedRegexes");
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading async_logging.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("queueCapacity", Math.clamp(queueCapacity, 512, 131072));
        obj.addProperty("redirectSysOut", redirectSysOut);
        obj.addProperty("filterEnabled", filterEnabled);
        obj.addProperty("filterSysOut", filterSysOut);
        obj.add("blockedLevels", toJsonArray(blockedLevels));
        obj.add("blockedLoggers", toJsonArray(blockedLoggers));
        obj.add("blockedSubstrings", toJsonArray(blockedSubstrings));
        obj.add("blockedRegexes", toJsonArray(blockedRegexes));
        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
        }
    }

    public static void resetDefaults() {
        enabled = true;
        queueCapacity = 16384;
        redirectSysOut = false;
        filterEnabled = false;
        filterSysOut = false;
        blockedLevels = Collections.emptyList();
        blockedLoggers = Collections.emptyList();
        blockedSubstrings = Collections.emptyList();
        blockedRegexes = Collections.emptyList();
    }

    private static List<String> readStringList(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonArray()) {
            return Collections.emptyList();
        }
        JsonArray arr = obj.getAsJsonArray(key);
        List<String> out = new ArrayList<>(arr.size());
        for (JsonElement el : arr) {
            if (el.isJsonPrimitive()) {
                String s = el.getAsString();
                if (!s.isEmpty()) {
                    out.add(s);
                }
            }
        }
        return out.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(out);
    }

    private static JsonArray toJsonArray(List<String> list) {
        JsonArray arr = new JsonArray();
        if (list != null) {
            for (String s : list) {
                arr.add(s);
            }
        }
        return arr;
    }
}
