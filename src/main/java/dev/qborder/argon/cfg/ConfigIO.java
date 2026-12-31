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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ConfigIO {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private ConfigIO() {
    }

    public static JsonObject readObject(final Path path) throws IOException {
        String raw = Files.readString(path, StandardCharsets.UTF_8);
        JsonElement parsed = JsonParser.parseString(raw);
        if (!parsed.isJsonObject()) {
            throw new IllegalStateException("root is not an object");
        }
        return parsed.getAsJsonObject();
    }

    public static boolean writeAtomic(final Path dst, final String content) {
        try {
            Files.createDirectories(dst.getParent());
            Path tmp = dst.resolveSibling(dst.getFileName().toString() + ".tmp");
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            moveReplacing(tmp, dst);
            return true;
        } catch (IOException e) {
            ArgonLog.warn("failed saving {} ({})", dst.getFileName(), e.getMessage());
            return false;
        }
    }

    public static boolean writeJson(final Path dst, final Object value) {
        return writeAtomic(dst, GSON.toJson(value) + "\n");
    }

    public static void moveReplacing(final Path src, final Path dst) throws IOException {
        try {
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void backup(final Path src, final String tag) {
        if (!Files.exists(src)) {
            return;
        }
        try {
            Files.createDirectories(ArgonPaths.BACKUPS);
            Path dst = ArgonPaths.BACKUPS.resolve(tag + "-" + TS_FMT.format(Instant.now()) + ".json");
            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ArgonLog.warn("backup failed for {} ({})", src.getFileName(), e.getMessage());
        }
    }

    public static boolean getBool(final JsonObject obj, final String key, final boolean fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsBoolean() : fallback;
    }

    public static int getInt(final JsonObject obj, final String key, final int fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsInt() : fallback;
    }

    public static int getIntClamped(final JsonObject obj, final String key, final int fallback, final int min, final int max) {
        return Math.clamp(getInt(obj, key, fallback), min, max);
    }

    public static String getString(final JsonObject obj, final String key, final String fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : fallback;
    }

    public static String getChoice(final JsonObject obj, final String key, final String fallback, final String... allowed) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return fallback;
        }
        String val = obj.get(key).getAsString();
        for (String option : allowed) {
            if (option.equals(val)) {
                return val;
            }
        }
        return fallback;
    }

    public static List<String> getStringList(final JsonObject obj, final String key) {
        if (!obj.has(key) || !obj.get(key).isJsonArray()) {
            return List.of();
        }
        JsonArray arr = obj.getAsJsonArray(key);
        List<String> out = new ArrayList<>(arr.size());
        for (JsonElement element : arr) {
            if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                String val = element.getAsString().trim();
                if (!val.isEmpty()) {
                    out.add(val);
                }
            }
        }
        return out.isEmpty() ? List.of() : Collections.unmodifiableList(out);
    }
}
