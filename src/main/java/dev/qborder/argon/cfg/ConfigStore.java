package dev.qborder.argon.cfg;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class ConfigStore {
    public static final int SCHEMA_VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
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
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) {
                throw new IllegalStateException("root is not an object");
            }
            JsonObject root = parsed.getAsJsonObject();
            int fileSchema = root.has("schema") && root.get("schema").isJsonPrimitive() ? root.get("schema").getAsInt() : 0;
            if (fileSchema < SCHEMA_VERSION) {
                backupFile(file, category.slug() + "-v" + fileSchema);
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
            backupFile(file, category.slug() + "-corrupt");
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
        writeAtomic(ArgonPaths.settingsFile(category), GSON.toJson(root) + "\n");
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
        writeAtomic(ArgonPaths.profileFile(name), GSON.toJson(root) + "\n");
    }

    public static boolean loadProfile(final String name) {
        requireValidProfileName(name);
        Path file = ArgonPaths.profileFile(name);
        if (!Files.exists(file)) {
            return false;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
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

    private static void backupFile(final Path src, final String tag) {
        if (!Files.exists(src)) {
            return;
        }
        try {
            Files.createDirectories(ArgonPaths.BACKUPS);
            String stamp = TS_FMT.format(Instant.now());
            Path dst = ArgonPaths.BACKUPS.resolve(tag + "-" + stamp + ".json");
            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ArgonLog.warn("backup failed for {} ({})", src.getFileName(), e.getMessage());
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
            ArgonLog.warn("write failed for {} ({})", dst.getFileName(), e.getMessage());
        }
    }
}
