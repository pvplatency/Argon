package dev.qborder.argon.blockentity.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.qborder.argon.blockentity.BlockEntityCore;
import dev.qborder.argon.blockentity.compat.ModCompat;
import dev.qborder.argon.blockentity.resources.ResourceUtil;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.cfg.ConfigRegistry;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.Minecraft;

public final class BlockEntityConfig {
    public static final Map<String, BlockEntityOption<?>> ALL_OPTIONS = new HashMap<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = ArgonPaths.SETTINGS.resolve("block_entities.json");
    private static Map<String, String> loadedSettings = loadSettings();
    private static boolean dirty;

    public static final ConfigRegistry.Module MODULE = new ConfigRegistry.Module() {
        @Override
        public String id() {
            return "block_entities";
        }

        @Override
        public void load() {
            loadedSettings = loadSettings();
            applyLoadedValues();
            dirty = false;
        }

        @Override
        public void reload() {
            load();
        }

        @Override
        public void save() {
            saveSettings();
        }

        @Override
        public void resetDefaults() {
            BlockEntityConfig.resetDefaults();
            dirty = true;
        }

        @Override
        public boolean isDirty() {
            return dirty;
        }
    };

    private static final Runnable EMPTY_ACTION = () -> {
    };
    private static final Runnable RELOAD_RESOURCES_ACTION = () -> {
        ModCompat.preventConflictsWithVanillin();
        ResourceUtil.clearCache();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.levelExtractor != null) {
            mc.levelExtractor.allChanged();
        }
    };
    private static final Runnable RELOAD_CHUNKS_ACTION = () -> {
        ModCompat.preventConflictsWithVanillin();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.levelExtractor != null) {
            mc.levelExtractor.allChanged();
        }
    };

    private static final boolean INCOMPATIBLE = ModCompat.isIncompatibilityDetected();

    public static final BlockEntityOption<Boolean> MOD_TOGGLE = opt("mod_toggle", true, RELOAD_RESOURCES_ACTION);
    public static final BlockEntityOption<Boolean> EMF_COMPAT = opt("emf_compat", true, RELOAD_RESOURCES_ACTION);
    public static final BlockEntityOption<Boolean> VANILLIN_COMPAT = opt("vanillin_compat", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> MODEL_OPTIMIZATION = opt("optimized_models", true, RELOAD_RESOURCES_ACTION);
    public static final BlockEntityOption<Boolean> GENERATE_CULLFACES = opt("generate_cullfaces", true, RELOAD_RESOURCES_ACTION);
    public static final BlockEntityOption<Integer> BLOCK_ENTITY_RENDER_DISTANCE = opt("block_entity_render_distance", 64, EMPTY_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_CHESTS = opt("optimized_chest", !INCOMPATIBLE, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> CHEST_AMBIENT_OCCLUSION = opt("chest_ambient_occlusion", false, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_BANNERS = opt("optimized_banner", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> BANNER_AMBIENT_OCCLUSION = opt("banner_ambient_occlusion", true, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_SIGNS = opt("optimized_sign", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> SIGN_AMBIENT_OCCLUSION = opt("sign_ambient_occlusion", true, RELOAD_RESOURCES_ACTION);
    public static final BlockEntityOption<Boolean> SIGN_TEXT_CULLING = opt("sign_text_culling", true, EMPTY_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_SHULKER_BOXES = opt("optimized_shulker_box", !INCOMPATIBLE, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> SHULKER_BOX_AMBIENT_OCCLUSION = opt("shulker_box_ambient_occlusion", false, RELOAD_RESOURCES_ACTION);
    public static final BlockEntityOption<Boolean> SHULKER_BOX_BLOCK_STATE_CULLING = opt("shulker_box_block_state_culling", true, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_SKULLS = opt("optimized_skull", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> SKULL_AMBIENT_OCCLUSION = opt("skull_ambient_occlusion", false, RELOAD_RESOURCES_ACTION);
    public static final BlockEntityOption<Boolean> CUSTOM_SKULLS = opt("built_in_custom_skull", true, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_BEDS = opt("optimized_bed", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> BED_AMBIENT_OCCLUSION = opt("bed_ambient_occlusion", true, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_BELLS = opt("optimized_bell", !INCOMPATIBLE, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> BELL_AMBIENT_OCCLUSION = opt("bell_ambient_occlusion", true, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_DECORATED_POTS = opt("optimized_decorated_pot", !INCOMPATIBLE, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> DECORATED_POT_AMBIENT_OCCLUSION = opt("decorated_pot_ambient_occlusion", false, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_COPPER_GOLEMS = opt("optimized_copper_golem", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> COPPER_GOLEM_AMBIENT_OCCLUSION = opt("copper_golem_ambient_occlusion", true, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_LECTERNS = opt("optimized_lectern", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> LECTERN_AMBIENT_OCCLUSION = opt("lectern_ambient_occlusion", true, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_SHELVES = opt("optimized_shelf", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> OPTIMISED_CAMPFIRES = opt("optimized_campfire", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> OPTIMISED_BEACONS = opt("optimized_beacon", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> OPTIMISED_SPAWNERS = opt("optimized_spawner", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> OPTIMISED_VAULTS = opt("optimized_vault", true, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> OPTIMISED_BRUSHABLES = opt("optimized_brushable", true, RELOAD_CHUNKS_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_CUSHIONS = opt("optimized_cushion", !INCOMPATIBLE, RELOAD_CHUNKS_ACTION);
    public static final BlockEntityOption<Boolean> CUSHION_AMBIENT_OCCLUSION = opt("cushion_ambient_occlusion", false, RELOAD_RESOURCES_ACTION);

    public static final BlockEntityOption<Boolean> OPTIMISED_PIPEZ_PIPES = opt("optimized_pipez_pipes", true, RELOAD_CHUNKS_ACTION);

    public static final Map<String, BlockEntityOption<Boolean>> GROUP_TOGGLE_SETTINGS = Map.ofEntries(
        Map.entry("chest", OPTIMISED_CHESTS),
        Map.entry("banner", OPTIMISED_BANNERS),
        Map.entry("shulker_box", OPTIMISED_SHULKER_BOXES),
        Map.entry("skull", OPTIMISED_SKULLS),
        Map.entry("bell", OPTIMISED_BELLS),
        Map.entry("decorated_pot", OPTIMISED_DECORATED_POTS),
        Map.entry("copper_golem_statue", OPTIMISED_COPPER_GOLEMS),
        Map.entry("sign", OPTIMISED_SIGNS),
        Map.entry("hanging_sign", OPTIMISED_SIGNS),
        Map.entry("bed", OPTIMISED_BEDS),
        Map.entry("lectern", OPTIMISED_LECTERNS),
        Map.entry("pipez_pipes", OPTIMISED_PIPEZ_PIPES)
    );

    private BlockEntityConfig() {
    }

    public static void saveSettings() {
        Map<String, String> map = toMap(ALL_OPTIONS.values());
        Set<Runnable> actions = new HashSet<>();

        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(map, writer);
            }
            Set<String> keys = new HashSet<>();
            keys.addAll(map.keySet());
            keys.addAll(loadedSettings.keySet());
            for (String key : keys) {
                if (!Objects.equals(map.get(key), loadedSettings.get(key))) {
                    BlockEntityOption<?> option = ALL_OPTIONS.get(key);
                    if (option != null) {
                        Runnable action = option.getRunnable();
                        if (actions.add(action)) {
                            action.run();
                        }
                    }
                }
            }
            loadedSettings = map;
            dirty = false;
        } catch (IOException e) {
            ArgonLog.warn("failed saving block_entities.json ({})", e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public static void resetDefaults() {
        for (BlockEntityOption<?> option : ALL_OPTIONS.values()) {
            ((BlockEntityOption<Object>) option).setValue(option.getDefaultValue());
        }
    }

    @SuppressWarnings("unchecked")
    private static void applyLoadedValues() {
        for (BlockEntityOption<?> option : ALL_OPTIONS.values()) {
            Object val = readValue(option.getId(), option.getDefaultValue());
            ((BlockEntityOption<Object>) option).setValue(val);
        }
    }

    private static Map<String, String> toMap(Collection<BlockEntityOption<?>> options) {
        Map<String, String> map = new LinkedHashMap<>();
        for (BlockEntityOption<?> option : options) {
            if (!Objects.equals(option.getValue(), option.getDefaultValue())) {
                map.put(option.getId(), String.valueOf(option.getValue()));
            }
        }
        return map;
    }

    private static Map<String, String> loadSettings() {
        if (!Files.exists(CONFIG_PATH)) {
            return new HashMap<>();
        }
        try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
            Type type = new TypeToken<Map<String, String>>() {}.getType();
            Map<String, String> map = GSON.fromJson(reader, type);
            return map != null ? map : new HashMap<>();
        } catch (Exception e) {
            ArgonLog.warn("bad block_entities.json, using defaults ({})", e.getMessage());
            return new HashMap<>();
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T readValue(String key, T defaultValue) {
        if (key.equals("sign_text_culling") && ModCompat.isSignTextBufferingEnabled()) {
            return (T) Boolean.FALSE;
        }
        if (loadedSettings == null || !loadedSettings.containsKey(key)) {
            return defaultValue;
        }
        String raw = loadedSettings.get(key);
        try {
            if (defaultValue instanceof Integer) {
                return (T) Integer.valueOf(raw);
            }
            if (defaultValue instanceof Boolean) {
                return (T) Boolean.valueOf(Boolean.parseBoolean(raw));
            }
            if (defaultValue instanceof Float) {
                return (T) Float.valueOf(raw);
            }
            if (defaultValue instanceof Double) {
                return (T) Double.valueOf(raw);
            }
        } catch (Exception ignored) {
        }
        return defaultValue;
    }

    private static <T> BlockEntityOption<T> opt(String id, T defaultValue, Runnable action) {
        return new BlockEntityOption<>(id, readValue(id, defaultValue), defaultValue, action);
    }
}
