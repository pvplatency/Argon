package dev.qborder.argon.cfg;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Set;

public final class UiConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
    private static final int SCHEMA_VERSION = 2;

    public static boolean showBtnTitle = true;
    public static boolean showBtnPause = true;
    public static boolean showBtnVideoSettings = true;
    public static boolean showWatermarkTitle = false;
    public static boolean showWatermarkPause = false;
    public static boolean sidebarCollapsed = false;
    public static boolean settingsViewed = false;
    public static String navStyle = "topbar";
    public static String searchStyle = "header";
    public static boolean showInlineDesc = true;
    public static String blurMode = "gaussian";
    public static int blurRadius = 12;
    public static boolean debugLogs = false;

    private static final Set<String> seenInPriorSessions = new LinkedHashSet<>();
    private static final Set<String> seenThisSession = new LinkedHashSet<>();
    private static final Set<String> persistedSeenNew = new LinkedHashSet<>();

    private UiConfig() {
    }

    public static Path file() {
        return ArgonPaths.SETTINGS.resolve("ui.json");
    }

    public static void load() {
        Path path = file();
        if (!Files.exists(path)) {
            save();
            return;
        }
        boolean needsWrite = false;
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) {
                throw new IllegalStateException("root is not an object");
            }
            JsonObject root = parsed.getAsJsonObject();
            int schema = root.has("schema") && root.get("schema").isJsonPrimitive() ? root.get("schema").getAsInt() : 0;
            if (schema < SCHEMA_VERSION) {
                backup(path, "ui-v" + schema);
                needsWrite = true;
            }
            showBtnTitle = readBool(root, "show_btn_title", true);
            showBtnPause = readBool(root, "show_btn_pause", true);
            showBtnVideoSettings = readBool(root, "show_btn_video_settings", true);
            showWatermarkTitle = readBool(root, "show_watermark_title", false);
            showWatermarkPause = readBool(root, "show_watermark_pause", false);
            sidebarCollapsed = readBool(root, "sidebar_collapsed", false);
            settingsViewed = readBool(root, "settings_viewed", false);
            navStyle = readChoice(root, "nav_style", "topbar", "topbar", "sidebar");
            searchStyle = readChoice(root, "search_style", "header", "header", "floating");
            showInlineDesc = readBool(root, "show_inline_desc", true);
            blurMode = readChoice4(root, "blur_mode", "gaussian", "off", "vanilla", "gaussian", "liquid_glass");
            blurRadius = readIntClamped(root, "blur_radius", 12, 4, 24);
            debugLogs = readBool(root, "debug_logs", false);
            seenInPriorSessions.clear();
            persistedSeenNew.clear();
            if (root.has("seen_new_badges") && root.get("seen_new_badges").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("seen_new_badges")) {
                    if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                        String id = el.getAsString().trim();
                        if (!id.isEmpty()) {
                            seenInPriorSessions.add(id);
                            persistedSeenNew.add(id);
                        }
                    }
                }
            }
            if (!root.has("show_btn_title")
                || !root.has("show_btn_pause")
                || !root.has("show_btn_video_settings")
                || !root.has("show_watermark_title")
                || !root.has("show_watermark_pause")
                || !root.has("sidebar_collapsed")
                || !root.has("settings_viewed")
                || !root.has("nav_style")
                || !root.has("search_style")
                || !root.has("show_inline_desc")
                || !root.has("blur_mode")
                || !root.has("blur_radius")
                || !root.has("debug_logs")
                || !root.has("seen_new_badges")) {
                needsWrite = true;
            }
        } catch (Throwable t) {
            ArgonLog.warn("bad ui config, backed up ({})", t.getMessage());
            backup(path, "ui-corrupt");
            showBtnTitle = true;
            showBtnPause = true;
            showBtnVideoSettings = true;
            showWatermarkTitle = false;
            showWatermarkPause = false;
            sidebarCollapsed = false;
            settingsViewed = false;
            navStyle = "topbar";
            searchStyle = "header";
            showInlineDesc = true;
            blurMode = "gaussian";
            blurRadius = 12;
            debugLogs = false;
            needsWrite = true;
        }
        if (needsWrite) {
            save();
        }
    }

    public static synchronized boolean shouldShowNewBadge(final String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        if (seenInPriorSessions.contains(id)) {
            return false;
        }
        if (seenThisSession.add(id) && persistedSeenNew.add(id)) {
            save();
        }
        return true;
    }

    public static void save() {
        JsonObject root = new JsonObject();
        root.addProperty("schema", SCHEMA_VERSION);
        root.addProperty("show_btn_title", showBtnTitle);
        root.addProperty("show_btn_pause", showBtnPause);
        root.addProperty("show_btn_video_settings", showBtnVideoSettings);
        root.addProperty("show_watermark_title", showWatermarkTitle);
        root.addProperty("show_watermark_pause", showWatermarkPause);
        root.addProperty("sidebar_collapsed", sidebarCollapsed);
        root.addProperty("settings_viewed", settingsViewed);
        root.addProperty("nav_style", navStyle);
        root.addProperty("search_style", searchStyle);
        root.addProperty("show_inline_desc", showInlineDesc);
        root.addProperty("blur_mode", blurMode);
        root.addProperty("blur_radius", blurRadius);
        root.addProperty("debug_logs", debugLogs);
        JsonArray seenArr = new JsonArray();
        for (String id : persistedSeenNew) {
            seenArr.add(id);
        }
        root.add("seen_new_badges", seenArr);
        writeAtomic(file(), GSON.toJson(root) + "\n");
    }

    private static boolean readBool(final JsonObject obj, final String key, final boolean fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsBoolean() : fallback;
    }

    private static int readIntClamped(final JsonObject obj, final String key, final int fallback, final int min, final int max) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return fallback;
        }
        int val = obj.get(key).getAsInt();
        return Math.max(min, Math.min(max, val));
    }

    private static String readChoice(final JsonObject obj, final String key, final String fallback, final String a, final String b) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return fallback;
        }
        String val = obj.get(key).getAsString();
        return (a.equals(val) || b.equals(val)) ? val : fallback;
    }

    private static String readChoice4(final JsonObject obj, final String key, final String fallback, final String a, final String b, final String c, final String d) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return fallback;
        }
        String val = obj.get(key).getAsString();
        return (a.equals(val) || b.equals(val) || c.equals(val) || d.equals(val)) ? val : fallback;
    }

    private static void backup(final Path src, final String tag) {
        try {
            Files.createDirectories(ArgonPaths.BACKUPS);
            Path dst = ArgonPaths.BACKUPS.resolve(tag + "-" + TS_FMT.format(Instant.now()) + ".json");
            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ArgonLog.warn("ui backup failed ({})", e.getMessage());
        }
    }

    private static void writeAtomic(final Path dst, final String content) {
        try {
            Files.createDirectories(dst.getParent());
            Path tmp = dst.resolveSibling(dst.getFileName().toString() + ".tmp");
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, dst, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tmp, dst, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            ArgonLog.warn("ui write failed ({})", e.getMessage());
        }
    }
}
