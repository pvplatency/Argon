package dev.qborder.argon.advancement;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigIO;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public final class AdvancementConfig {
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

    public static final ConfigRegistry.Module MODULE = ConfigRegistry.module(
        "advancements",
        AdvancementConfig::load,
        () -> {
            loaded = false;
            load();
        },
        AdvancementConfig::save,
        () -> {
            resetDefaults();
            dirty = true;
        },
        () -> dirty
    );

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
            JsonObject obj = ConfigIO.readObject(path);
            enabled = ConfigIO.getBool(obj, "enabled", true);
            indexInventoryTrigger = ConfigIO.getBool(obj, "indexInventoryTrigger", true);
            indexRecipeTrigger = ConfigIO.getBool(obj, "indexRecipeTrigger", true);
            lazyLootContext = ConfigIO.getBool(obj, "lazyLootContext", true);
            skipUnchangedSaves = ConfigIO.getBool(obj, "skipUnchangedSaves", true);
            disableRecipeAdvancements = ConfigIO.getBool(obj, "disableRecipeAdvancements", false);
            disabledAdvancements = ConfigIO.getStringList(obj, "disabledAdvancements");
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

        if (ConfigIO.writeJson(file(), obj)) {
            dirty = false;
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
}
