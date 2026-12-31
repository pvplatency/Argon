package dev.qborder.argon.cfg;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class UiConfig {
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
    public static String accentPreset = "argon";
    public static boolean debugLogs = false;
    public static String lastSeenVersion = "";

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
            JsonObject root = ConfigIO.readObject(path);
            int schema = ConfigIO.getInt(root, "schema", 0);
            if (schema < SCHEMA_VERSION) {
                ConfigIO.backup(path, "ui-v" + schema);
                needsWrite = true;
            }
            showBtnTitle = ConfigIO.getBool(root, "show_btn_title", true);
            showBtnPause = ConfigIO.getBool(root, "show_btn_pause", true);
            showBtnVideoSettings = ConfigIO.getBool(root, "show_btn_video_settings", true);
            showWatermarkTitle = ConfigIO.getBool(root, "show_watermark_title", false);
            showWatermarkPause = ConfigIO.getBool(root, "show_watermark_pause", false);
            sidebarCollapsed = ConfigIO.getBool(root, "sidebar_collapsed", false);
            settingsViewed = ConfigIO.getBool(root, "settings_viewed", false);
            navStyle = ConfigIO.getChoice(root, "nav_style", "topbar", "topbar", "sidebar");
            searchStyle = ConfigIO.getChoice(root, "search_style", "header", "header", "floating");
            showInlineDesc = ConfigIO.getBool(root, "show_inline_desc", true);
            blurMode = ConfigIO.getChoice(root, "blur_mode", "gaussian", "off", "vanilla", "gaussian", "liquid_glass");
            blurRadius = ConfigIO.getIntClamped(root, "blur_radius", 12, 4, 24);
            accentPreset = ConfigIO.getChoice(root, "accent_preset", "argon", "argon", "amethyst", "rose", "emerald", "amber", "ice");
            debugLogs = ConfigIO.getBool(root, "debug_logs", false);
            lastSeenVersion = ConfigIO.getString(root, "last_seen_version", "");
            seenInPriorSessions.clear();
            persistedSeenNew.clear();
            List<String> seenList = ConfigIO.getStringList(root, "seen_new_badges");
            seenInPriorSessions.addAll(seenList);
            persistedSeenNew.addAll(seenList);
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
                || !root.has("accent_preset")
                || !root.has("debug_logs")
                || !root.has("last_seen_version")
                || !root.has("seen_new_badges")) {
                needsWrite = true;
            }
        } catch (Throwable t) {
            ArgonLog.warn("bad ui config, backed up ({})", t.getMessage());
            ConfigIO.backup(path, "ui-corrupt");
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
            accentPreset = "argon";
            debugLogs = false;
            lastSeenVersion = "";
            needsWrite = true;
        }
        if (needsWrite) {
            save();
        }
    }

    public static synchronized boolean isNewBadgeActive(final String id) {
        return id != null && !id.isEmpty() && !seenInPriorSessions.contains(id);
    }

    public static synchronized boolean shouldShowNewBadge(final String id) {
        if (!isNewBadgeActive(id)) {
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
        root.addProperty("accent_preset", accentPreset);
        root.addProperty("debug_logs", debugLogs);
        root.addProperty("last_seen_version", lastSeenVersion);
        JsonArray seenArr = new JsonArray();
        for (String id : persistedSeenNew) {
            seenArr.add(id);
        }
        root.add("seen_new_badges", seenArr);
        ConfigIO.writeJson(file(), root);
    }
}
