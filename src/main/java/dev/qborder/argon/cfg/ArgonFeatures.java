package dev.qborder.argon.cfg;

import dev.qborder.argon.advancement.AdvancementConfig;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.cull.EntityCullConfig;
import dev.qborder.argon.cull.LeafCullConfig;
import dev.qborder.argon.entity.EntityRenderConfig;
import dev.qborder.argon.item.ItemRenderConfig;
import dev.qborder.argon.locator.LocatorConfig;
import dev.qborder.argon.logging.AsyncLogConfig;
import dev.qborder.argon.net.FastPinger;
import dev.qborder.argon.pack.PackConfig;
import dev.qborder.argon.pregen.PregenConfig;
import dev.qborder.argon.save.BackgroundSaveConfig;
import dev.qborder.argon.startup.StartupConfig;
import dev.qborder.argon.text.TextConfig;

public final class ArgonFeatures {
    public static Feature CULL_LEAVES;
    public static Feature ENTITY_CULLING;
    public static Feature INSTANCED_ENTITIES;
    public static Feature INSTANCED_ITEMS;
    public static Feature OPTIMIZE_TEXT_RENDERING;
    public static Feature OPTIMIZE_BLOCK_ENTITIES;
    public static Feature FAST_CHUNK_LOADING;
    public static Feature WORLD_PREGENERATOR;
    public static Feature BACKGROUND_SAVING;
    public static Feature ASYNC_STRUCTURE_LOCATOR;
    public static Feature OPTIMIZE_ADVANCEMENTS;
    public static Feature FAST_SERVER_LIST;
    public static Feature FAST_RESOURCE_PACKS;
    public static Feature FAST_STARTUP;
    public static Feature ASYNC_LOGGING;

    private static boolean registered;

    private ArgonFeatures() {
    }

    public static void registerAll() {
        if (registered) {
            return;
        }
        registered = true;

        CULL_LEAVES = Feature.define("cull_leaves", Category.GRAPHICS)
            .defaultVal(true)
            .effect(ApplyEffect.RELOAD_CHUNKS)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> LeafCullConfig.enabled = enabled)
            .register();

        ENTITY_CULLING = Feature.define("entity_culling", Category.GRAPHICS)
            .defaultVal(true)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.BETA)
            .onChange(enabled -> {
                EntityCullConfig.enabled = enabled;
                if (!enabled) {
                    dev.qborder.argon.cull.EntityCuller.clear();
                }
            })
            .register();

        INSTANCED_ENTITIES = Feature.define("instanced_entities", Category.GRAPHICS)
            .defaultVal(false)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.EXP)
            .onChange(enabled -> EntityRenderConfig.enabled = enabled)
            .register();

        INSTANCED_ITEMS = Feature.define("instanced_items", Category.GRAPHICS)
            .defaultVal(false)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.EXP)
            .onChange(enabled -> ItemRenderConfig.enabled = enabled)
            .register();

        OPTIMIZE_TEXT_RENDERING = Feature.define("optimize_text_rendering", Category.GRAPHICS)
            .defaultVal(true)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> TextConfig.enabled = enabled)
            .register();

        OPTIMIZE_BLOCK_ENTITIES = Feature.define("optimize_block_entities", Category.GRAPHICS)
            .defaultVal(true)
            .effect(ApplyEffect.RELOAD_CHUNKS)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> BlockEntityConfig.MOD_TOGGLE.setValue(enabled))
            .register();

        FAST_CHUNK_LOADING = Feature.define("fast_chunk_loading", Category.WORLD)
            .defaultVal(false)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.BETA)
            .onChange(enabled -> {
                ChunkLoadConfig.enabled = enabled;
                ChunkLoadConfig.applyRuntime();
            })
            .register();

        WORLD_PREGENERATOR = Feature.define("world_pregenerator", Category.WORLD)
            .defaultVal(false)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.BETA)
            .onChange(enabled -> PregenConfig.enabled = enabled)
            .register();

        BACKGROUND_SAVING = Feature.define("background_saving", Category.WORLD)
            .defaultVal(false)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .badge(FeatureBadge.BETA)
            .onChange(enabled -> BackgroundSaveConfig.enabled = enabled)
            .register();

        ASYNC_STRUCTURE_LOCATOR = Feature.define("async_structure_locator", Category.WORLD)
            .defaultVal(true)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> LocatorConfig.enabled = enabled)
            .register();

        OPTIMIZE_ADVANCEMENTS = Feature.define("optimize_advancements", Category.WORLD)
            .defaultVal(true)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> AdvancementConfig.enabled = enabled)
            .register();

        FAST_SERVER_LIST = Feature.define("fast_server_list", Category.MISC)
            .defaultVal(true)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> {
                if (!enabled) {
                    FastPinger.clearCache();
                }
            })
            .register();

        FAST_RESOURCE_PACKS = Feature.define("fast_resource_packs", Category.MISC)
            .defaultVal(true)
            .effect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> PackConfig.enabled = enabled)
            .register();

        FAST_STARTUP = Feature.define("fast_startup", Category.MISC)
            .defaultVal(true)
            .effect(ApplyEffect.RESTART_GAME)
            .impact(OptionImpact.HIGH)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> StartupConfig.enabled = enabled)
            .register();

        ASYNC_LOGGING = Feature.define("async_logging", Category.MISC)
            .defaultVal(true)
            .effect(ApplyEffect.RESTART_GAME)
            .impact(OptionImpact.MEDIUM)
            .badge(FeatureBadge.NEW)
            .onChange(enabled -> AsyncLogConfig.enabled = enabled)
            .register();
    }

    public static void syncFromConfigs() {
        CULL_LEAVES.applyLoaded(LeafCullConfig.enabled);
        ENTITY_CULLING.applyLoaded(EntityCullConfig.enabled);
        INSTANCED_ENTITIES.applyLoaded(EntityRenderConfig.enabled);
        INSTANCED_ITEMS.applyLoaded(ItemRenderConfig.enabled);
        OPTIMIZE_TEXT_RENDERING.applyLoaded(TextConfig.enabled);
        OPTIMIZE_BLOCK_ENTITIES.applyLoaded(BlockEntityConfig.MOD_TOGGLE.getValue());
        FAST_CHUNK_LOADING.applyLoaded(ChunkLoadConfig.enabled);
        WORLD_PREGENERATOR.applyLoaded(PregenConfig.enabled);
        BACKGROUND_SAVING.applyLoaded(BackgroundSaveConfig.enabled);
        ASYNC_STRUCTURE_LOCATOR.applyLoaded(LocatorConfig.enabled);
        OPTIMIZE_ADVANCEMENTS.applyLoaded(AdvancementConfig.enabled);
        FAST_RESOURCE_PACKS.applyLoaded(PackConfig.enabled);
        FAST_STARTUP.applyLoaded(StartupConfig.enabled);
        ASYNC_LOGGING.applyLoaded(AsyncLogConfig.enabled);
    }
}
