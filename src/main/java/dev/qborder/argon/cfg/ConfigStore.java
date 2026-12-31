package dev.qborder.argon.cfg;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class ConfigStore {
    public static final int SCHEMA_VERSION = 1;
    private static final Pattern VALID_PROFILE = Pattern.compile("[a-zA-Z0-9_-]{1,64}");

    private ConfigStore() {
    }

    public static void loadAll() {
        for (Category cat : Category.values()) {
            loadCategory(cat);
        }
    }

    public static void saveAll() {
        for (Category cat : Category.values()) {
            saveCategory(cat);
        }
    }

    public static void loadCategory(final Category category) {
        Path file = ArgonPaths.settingsFile(category);
        List<Feature> features = FeatureRegistry.byCategory(category);
        if (!Files.exists(file)) {
            for (Feature f : features) {
                f.applyLoaded(f.defaultVal());
            }
            saveCategory(category);
            return;
        }

        boolean needsWrite = false;
        try {
            JsonObject root = ConfigIO.readObject(file);
            int fileSchema = ConfigIO.getInt(root, "schema", 0);
            if (fileSchema < SCHEMA_VERSION) {
                ConfigIO.backup(file, category.slug() + "-v" + fileSchema);
                needsWrite = true;
            }
            JsonObject map = root.has("features") && root.get("features").isJsonObject() ? root.getAsJsonObject("features") : null;
            if (map == null) {
                needsWrite = true;
            }
            for (Feature f : features) {
                if (map != null && map.has(f.id()) && map.get(f.id()).isJsonPrimitive()) {
                    f.applyLoaded(map.get(f.id()).getAsBoolean());
                } else {
                    f.applyLoaded(f.defaultVal());
                    needsWrite = true;
                }
            }
        } catch (Throwable t) {
            ArgonLog.warn("bad config {}, backed up ({})", file.getFileName(), t.getMessage());
            ConfigIO.backup(file, category.slug() + "-corrupt");
            for (Feature f : features) {
                f.applyLoaded(f.defaultVal());
            }
            needsWrite = true;
        }

        if (needsWrite) {
            saveCategory(category);
        }
    }

    public static void saveCategory(final Category category) {
        JsonObject root = new JsonObject();
        root.addProperty("schema", SCHEMA_VERSION);
        JsonObject map = new JsonObject();
        for (Feature f : FeatureRegistry.byCategory(category)) {
            map.addProperty(f.id(), f.isEnabled());
        }
        root.add("features", map);
        ConfigIO.writeJson(ArgonPaths.settingsFile(category), root);
    }

    public static void saveProfile(final String name) {
        requireValidProfileName(name);
        JsonObject root = new JsonObject();
        root.addProperty("schema", SCHEMA_VERSION);
        JsonObject map = new JsonObject();
        for (Feature f : FeatureRegistry.all()) {
            map.addProperty(f.id(), f.isEnabled());
        }
        root.add("features", map);
        ConfigIO.writeJson(ArgonPaths.profileFile(name), root);
    }

    public static boolean loadProfile(final String name) {
        requireValidProfileName(name);
        Path file = ArgonPaths.profileFile(name);
        if (!Files.exists(file)) {
            return false;
        }
        try {
            JsonObject root = ConfigIO.readObject(file);
            JsonObject map = root.has("features") && root.get("features").isJsonObject() ? root.getAsJsonObject("features") : null;
            if (map == null) {
                return false;
            }
            for (Map.Entry<String, JsonElement> entry : map.entrySet()) {
                Feature f = FeatureRegistry.get(entry.getKey());
                if (f != null && entry.getValue().isJsonPrimitive()) {
                    f.setEnabled(entry.getValue().getAsBoolean());
                }
            }
            saveAll();
            return true;
        } catch (Throwable t) {
            ArgonLog.warn("bad profile {} ({})", name, t.getMessage());
            return false;
        }
    }

    public static List<String> listProfiles() {
        List<String> out = new ArrayList<>();
        if (!Files.isDirectory(ArgonPaths.PROFILES)) {
            return out;
        }
        try (Stream<Path> stream = Files.list(ArgonPaths.PROFILES)) {
            stream.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".json"))
                .sorted()
                .forEach(p -> {
                    String fn = p.getFileName().toString();
                    out.add(fn.substring(0, fn.length() - 5));
                });
        } catch (IOException e) {
            ArgonLog.warn("failed reading profiles dir ({})", e.getMessage());
        }
        return out;
    }

    private static void requireValidProfileName(final String name) {
        if (!VALID_PROFILE.matcher(name).matches()) {
            throw new IllegalArgumentException("invalid profile name: " + name);
        }
    }
}
