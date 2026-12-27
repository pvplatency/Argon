package dev.qborder.argon.advancement;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public final class AdvancementConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final boolean EXTERNAL_MOD_LOADED = FabricLoader.getInstance().isModLoaded("achiopt");

    public static volatile boolean enabled = true;
    public static volatile boolean indexInventoryTrigger = true;
    public static volatile boolean indexRecipeTrigger = true;
    public static volatile boolean lazyLootContext = true;
    public static volatile boolean skipUnchangedSaves = true;
    public static volatile boolean disableRecipeAdvancements = false;
    public static volatile List<String> disabledAdvancements = List.of();

    private static boolean loaded;
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = new ConfigRegistry.Module() {
        @Override
        public String id() {
            return "advancements";
        }

        @Override
        public void load() {
            AdvancementConfig.load();
        }

        @Override
        public void reload() {
            loaded = false;
            AdvancementConfig.load();
        }

        @Override
        public void save() {
            AdvancementConfig.save();
        }

        @Override
        public void resetDefaults() {
            AdvancementConfig.resetDefaults();
            dirty = true;
        }

        @Override
        public boolean isDirty() {
            return dirty;
        }
    };

    private AdvancementConfig() {
    }

    public static boolean isActive() {
        return enabled && !EXTERNAL_MOD_LOADED;
    }

    public static boolean isExternalModLoaded() {
        return EXTERNAL_MOD_LOADED;
    }

    public static boolean shouldIndexInventory() {
        return isActive() && indexInventoryTrigger;
    }

    public static boolean shouldIndexRecipes() {
        return isActive() && indexRecipeTrigger;
    }

    public static boolean shouldUseLazyContext() {
        return isActive() && lazyLootContext;
    }

    public static boolean shouldSkipUnchangedSaves() {
        return isActive() && skipUnchangedSaves;
    }

    public static boolean shouldDisableRecipeAdvancements() {
        return isActive() && disableRecipeAdvancements;
    }

    public static List<String> getDisabledAdvancements() {
        return isActive() ? disabledAdvancements : List.of();
    }

    private static Path file() {
        return ArgonPaths.SETTINGS.resolve("advancements.json");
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
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            enabled = getBool(obj, "enabled", true);
            indexInventoryTrigger = getBool(obj, "indexInventoryTrigger", true);
            indexRecipeTrigger = getBool(obj, "indexRecipeTrigger", true);
            lazyLootContext = getBool(obj, "lazyLootContext", true);
            skipUnchangedSaves = getBool(obj, "skipUnchangedSaves", true);
            disableRecipeAdvancements = getBool(obj, "disableRecipeAdvancements", false);
            disabledAdvancements = getStringList(obj, "disabledAdvancements");
            dirty = false;
        } catch (Exception e) {
            ArgonLog.warn("failed reading advancements.json, resetting defaults ({})", e.getMessage());
            resetDefaults();
            save();
        }
    }

    public static synchronized void save() {
        JsonObject obj = new JsonObject();
        obj.addProperty("enabled", enabled);
        obj.addProperty("indexInventoryTrigger", indexInventoryTrigger);
        obj.addProperty("indexRecipeTrigger", indexRecipeTrigger);
        obj.addProperty("lazyLootContext", lazyLootContext);
        obj.addProperty("skipUnchangedSaves", skipUnchangedSaves);
        obj.addProperty("disableRecipeAdvancements", disableRecipeAdvancements);
        JsonArray list = new JsonArray();
        for (String entry : disabledAdvancements) {
            if (entry != null && !entry.isBlank()) {
                list.add(entry.trim());
            }
        }
        obj.add("disabledAdvancements", list);

        Path path = file();
        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(obj), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException ignored) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
        } catch (IOException e) {
            ArgonLog.warn("failed saving advancements.json ({})", e.getMessage());
        }
    }

    public static void resetDefaults() {
        enabled = true;
        indexInventoryTrigger = true;
        indexRecipeTrigger = true;
        lazyLootContext = true;
        skipUnchangedSaves = true;
        disableRecipeAdvancements = false;
        disabledAdvancements = List.of();
    }

    private static boolean getBool(JsonObject obj, String key, boolean fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsBoolean() : fallback;
    }

    private static List<String> getStringList(JsonObject obj, String key) {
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
