package dev.qborder.argon.gui.screens

import dev.qborder.argon.advancement.AdvancementConfig
import dev.qborder.argon.blockentity.compat.ModCompat
import dev.qborder.argon.blockentity.config.BlockEntityConfig
import dev.qborder.argon.blockentity.config.BlockEntityOption
import dev.qborder.argon.cfg.ApplyEffect
import dev.qborder.argon.cfg.ArgonFeatures
import dev.qborder.argon.cfg.Category
import dev.qborder.argon.cfg.Feature
import dev.qborder.argon.cfg.FeatureBadge
import dev.qborder.argon.cfg.FeatureRegistry
import dev.qborder.argon.cfg.OptionImpact
import dev.qborder.argon.cfg.UiConfig
import dev.qborder.argon.chunks.ChunkLoadConfig
import dev.qborder.argon.cull.EntityCullConfig
import dev.qborder.argon.cull.LeafCullConfig
import dev.qborder.argon.entity.EntityMeshCache
import dev.qborder.argon.entity.EntityRenderConfig
import dev.qborder.argon.item.ItemRenderConfig
import dev.qborder.argon.gui.options.ActionControl
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionFlag
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.options.OptionPage
import dev.qborder.argon.gui.options.SliderControl
import dev.qborder.argon.gui.options.TickBoxControl
import dev.qborder.argon.gui.widgets.Badge
import dev.qborder.argon.locator.LocatorConfig
import dev.qborder.argon.logging.AsyncLogConfig
import dev.qborder.argon.pack.PackConfig
import dev.qborder.argon.pregen.PregenConfig
import dev.qborder.argon.startup.StartupConfig
import dev.qborder.argon.text.TextConfig
import net.minecraft.network.chat.Component

object ArgonPages {

    fun createAll(): List<OptionPage> {
        return Category.entries.map { category ->
            val nameKey = "argon.category.${category.slug()}"
            val pageBuilder = OptionPage.builder()
                .name(Component.translatable(nameKey))

            val graphicsCustom = listOf(
                createLeafCullingOption(),
                createEntityCullingOption(),
                createInstancedEntitiesOption(),
                createInstancedItemsOption(),
                createTextOption(),
                createStaticPropsOption()
            )
            val chunkCustom = listOf(
                createChunkLoadingOption(),
                createPregenOption()
            )
            val simulationCustom = listOf(
                createLocatorOption(),
                createAdvancementsOption()
            )
            val miscCustom = listOf(
                createResourcePacksOption(),
                createStartupOption(),
                createAsyncLoggingOption()
            )

            val builtOptions = when (category) {
                Category.GRAPHICS -> graphicsCustom
                Category.WORLD -> chunkCustom + simulationCustom
                Category.MISC -> miscCustom
            }
            val builtIds = builtOptions.mapNotNull { it.id }.toSet()

            val registered = FeatureRegistry.byCategory(category)
                .filter { it.id() !in builtIds && !it.id().startsWith("test_") }
                .map { feature ->
                    val effect = feature.effect() ?: ApplyEffect.INSTANT
                    val optBuilder = Option.builder<Boolean>()
                        .id(feature.id())
                        .name(Component.translatable(feature.nameKey()))
                        .summary(Component.translatable(feature.summaryKey()))
                        .tooltip(Component.translatable(feature.descKey()))
                        .control(TickBoxControl.of(feature.isEnabled()))
                        .binding({ feature.isEnabled() }, { feature.setEnabled(it) })
                        .defaultValue(feature.defaultVal())
                        .applyEffect(effect)
                        .impact(feature.impact())
                        .badge(toBadge(feature.badge(), feature.id()))

                    when (effect) {
                        ApplyEffect.RELOAD_CHUNKS -> optBuilder.flag(OptionFlag.REQUIRES_RENDERER_RELOAD)
                        ApplyEffect.RESTART_GAME -> optBuilder.flag(OptionFlag.REQUIRES_GAME_RESTART)
                        ApplyEffect.INSTANT -> Unit
                    }

                    optBuilder.build()
                }

            when (category) {
                Category.GRAPHICS -> {
                    val rendering = OptionGroup.builder()
                        .name(Component.translatable("argon.group.rendering"))
                    graphicsCustom.forEach { rendering.option(it) }
                    registered.forEach { rendering.option(it) }
                    pageBuilder.group(rendering.build())
                }
                Category.WORLD -> {
                    val chunks = OptionGroup.builder()
                        .name(Component.translatable("argon.group.chunks"))
                    chunkCustom.forEach { chunks.option(it) }

                    val simulation = OptionGroup.builder()
                        .name(Component.translatable("argon.group.simulation"))
                    simulationCustom.forEach { simulation.option(it) }
                    registered.forEach { simulation.option(it) }

                    pageBuilder.group(chunks.build())
                    pageBuilder.group(simulation.build())
                }
                Category.MISC -> {
                    val general = OptionGroup.builder()
                        .name(Component.translatable("argon.group.general"))
                    registered.forEach { general.option(it) }
                    miscCustom.forEach { general.option(it) }
                    pageBuilder.group(general.build())
                }
            }

            pageBuilder.build()
        }
    }

    private fun trackedModName(modId: String): String =
        Component.translatable(ModCompat.trackedModNameKey(modId)).string

    private fun featureOption(
        feature: Feature,
        nameKey: String,
        descKey: String,
        children: List<Option<*>>,
        summaryKey: String = feature.summaryKey(),
        defaultExpanded: Boolean = false
    ): Option.Builder<Boolean> {
        val builder = Option.builder<Boolean>()
            .id(feature.id())
            .name(Component.translatable(nameKey))
            .summary(Component.translatable(summaryKey))
            .tooltip(Component.translatable(descKey))
            .control(TickBoxControl.toggle(feature.isEnabled()))
            .binding({ feature.isEnabled() }, { feature.setEnabled(it) })
            .defaultValue(feature.defaultVal())
            .applyEffect(feature.effect())
            .impact(feature.impact())
            .badge(toBadge(feature.badge(), feature.id()))
            .children(*children.toTypedArray(), defaultExpanded = defaultExpanded)
        if (feature.effect() == ApplyEffect.RELOAD_CHUNKS) {
            builder.flag(OptionFlag.REQUIRES_RENDERER_RELOAD)
        } else if (feature.effect() == ApplyEffect.RESTART_GAME) {
            builder.flag(OptionFlag.REQUIRES_GAME_RESTART)
        }
        return builder
    }

    private fun createLeafCullingOption(): Option<Boolean> {
        val depth = Option.builder<Int>()
            .id("leaf_cull_depth")
            .name(Component.translatable("argon.cull.depth"))
            .tooltip(Component.translatable("argon.cull.depth.desc"))
            .control(SliderControl.of(LeafCullConfig.depth, 1, 4, 1))
            .binding({ LeafCullConfig.depth }, { LeafCullConfig.depth = it })
            .defaultValue(2)
            .applyEffect(ApplyEffect.RELOAD_CHUNKS)
            .flag(OptionFlag.REQUIRES_RENDERER_RELOAD)
            .impact(OptionImpact.HIGH)
            .build()

        val randomRejection = Option.builder<Int>()
            .id("leaf_cull_random")
            .name(Component.translatable("argon.cull.random"))
            .tooltip(Component.translatable("argon.cull.random.desc"))
            .control(SliderControl.of(LeafCullConfig.randomRejection, 0, 100, 1))
            .binding({ LeafCullConfig.randomRejection }, { LeafCullConfig.randomRejection = it })
            .defaultValue(0)
            .applyEffect(ApplyEffect.RELOAD_CHUNKS)
            .flag(OptionFlag.REQUIRES_RENDERER_RELOAD)
            .impact(OptionImpact.MEDIUM)
            .build()

        val children = listOf<Option<*>>(
            depth,
            randomRejection,
            subToggle("argon.cull.mangrove_roots", "leaf_cull_mangrove_roots", { LeafCullConfig.mangroveRoots }, { LeafCullConfig.mangroveRoots = it }, OptionImpact.LOW, ApplyEffect.RELOAD_CHUNKS),
            subToggle("argon.cull.powder_snow", "leaf_cull_powder_snow", { LeafCullConfig.powderSnow }, { LeafCullConfig.powderSnow = it }, OptionImpact.LOW, ApplyEffect.RELOAD_CHUNKS)
        )

        return featureOption(ArgonFeatures.CULL_LEAVES, "argon.cull.master", "argon.cull.master.desc", children)
            .turnsOffWith("moreculling", trackedModName("moreculling"))
            .build()
    }

    private fun createEntityCullingOption(): Option<Boolean> {
        val maxRange = Option.builder<Int>()
            .id("entity_cull_range")
            .name(Component.translatable("argon.entity_cull.range"))
            .tooltip(Component.translatable("argon.entity_cull.range.desc"))
            .control(SliderControl.of(EntityCullConfig.maxRange, 16, 256, 8))
            .binding({ EntityCullConfig.maxRange }, { EntityCullConfig.maxRange = it })
            .defaultValue(96)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val maxTests = Option.builder<Int>()
            .id("entity_cull_tests")
            .name(Component.translatable("argon.entity_cull.tests"))
            .tooltip(Component.translatable("argon.entity_cull.tests.desc"))
            .control(SliderControl.of(EntityCullConfig.maxTestsPerFrame, 4, 128, 4))
            .binding({ EntityCullConfig.maxTestsPerFrame }, { EntityCullConfig.maxTestsPerFrame = it })
            .defaultValue(24)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val refreshMs = Option.builder<Int>()
            .id("entity_cull_refresh_ms")
            .name(Component.translatable("argon.entity_cull.refresh_ms"))
            .tooltip(Component.translatable("argon.entity_cull.refresh_ms.desc"))
            .control(SliderControl.of(EntityCullConfig.refreshMs, 40, 1000, 20))
            .binding({ EntityCullConfig.refreshMs }, { EntityCullConfig.refreshMs = it })
            .defaultValue(120)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.LOW)
            .build()

        val children = listOf<Option<*>>(
            maxRange,
            maxTests,
            refreshMs,
            subToggle("argon.entity_cull.skip_named", "entity_cull_skip_named", { EntityCullConfig.skipNamed }, { EntityCullConfig.skipNamed = it }, OptionImpact.NONE, ApplyEffect.INSTANT)
        )

        return featureOption(
            ArgonFeatures.ENTITY_CULLING,
            "argon.entity_cull.master",
            "argon.entity_cull.master.desc",
            children
        )
            .turnsOffWith("entityculling", "EntityCulling")
            .build()
    }

    private fun createAsyncLoggingOption(): Option<Boolean> {
        val queueCap = Option.builder<Int>()
            .id("async_log_queue")
            .name(Component.translatable("argon.async_log.queue"))
            .tooltip(Component.translatable("argon.async_log.queue.desc"))
            .control(SliderControl.of(AsyncLogConfig.queueCapacity, 1024, 65536, 1024))
            .binding({ AsyncLogConfig.queueCapacity }, { AsyncLogConfig.queueCapacity = it })
            .defaultValue(16384)
            .applyEffect(ApplyEffect.RESTART_GAME)
            .flag(OptionFlag.REQUIRES_GAME_RESTART)
            .impact(OptionImpact.LOW)
            .build()

        val children = listOf<Option<*>>(
            queueCap,
            subToggle("argon.async_log.redirect_sysout", "async_log_sysout", { AsyncLogConfig.redirectSysOut }, { AsyncLogConfig.redirectSysOut = it }, OptionImpact.LOW, ApplyEffect.RESTART_GAME),
            subToggle("argon.async_log.filter_enabled", "async_log_filter", { AsyncLogConfig.filterEnabled }, { AsyncLogConfig.filterEnabled = it }, OptionImpact.LOW, ApplyEffect.INSTANT),
            subToggle("argon.async_log.filter_sysout", "async_log_filter_sysout", { AsyncLogConfig.filterSysOut }, { AsyncLogConfig.filterSysOut = it }, OptionImpact.LOW, ApplyEffect.RESTART_GAME)
        )

        return featureOption(
            ArgonFeatures.ASYNC_LOGGING,
            "argon.async_log.master",
            "argon.async_log.master.desc",
            children
        )
            .turnsOffWith("asynclogger", "AsyncLogger")
            .turnsOffWith("logbegone", "Log Begone")
            .build()
    }

    private fun createInstancedEntitiesOption(): Option<Boolean> {
        val minBatchSize = Option.builder<Int>()
            .id("entity_min_batch_size")
            .name(Component.translatable("argon.entity.min_batch_size"))
            .tooltip(Component.translatable("argon.entity.min_batch_size.desc"))
            .control(SliderControl.of(EntityRenderConfig.minBatchSize, 2, 16, 1))
            .binding({ EntityRenderConfig.minBatchSize }, { EntityRenderConfig.minBatchSize = it })
            .defaultValue(2)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val clearCache = Option.builder<Boolean>()
            .id("entity_clear_cache")
            .name(Component.translatable("argon.entity.clear_cache"))
            .tooltip(Component.translatable("argon.entity.clear_cache.desc"))
            .control(ActionControl.of(Component.translatable("argon.entity.clear_cache.btn")) {
                EntityMeshCache.clearCache()
            })
            .binding({ false }, { })
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.NONE)
            .build()

        val children = listOf<Option<*>>(
            minBatchSize,
            subToggle("argon.entity.disk_cache", "entity_disk_cache", { EntityRenderConfig.diskCache }, { EntityRenderConfig.diskCache = it }, OptionImpact.LOW, ApplyEffect.INSTANT),
            subToggle("argon.entity.disable_with_shaders", "entity_disable_with_shaders", { EntityRenderConfig.disableWithShaders }, { EntityRenderConfig.disableWithShaders = it }, OptionImpact.NONE, ApplyEffect.INSTANT),
            clearCache
        )

        return featureOption(
            ArgonFeatures.INSTANCED_ENTITIES,
            "argon.entity.master",
            "argon.entity.master.desc",
            children
        ).build()
    }

    private fun createInstancedItemsOption(): Option<Boolean> {
        val budget = Option.builder<Int>()
            .id("item_budget_ms")
            .name(Component.translatable("argon.item.budget_ms"))
            .tooltip(Component.translatable("argon.item.budget_ms.desc"))
            .control(SliderControl.of(ItemRenderConfig.budgetMs.toInt(), 0, 20, 1))
            .binding({ ItemRenderConfig.budgetMs.toInt() }, { ItemRenderConfig.budgetMs = it.toDouble() })
            .defaultValue(2)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val children = listOf<Option<*>>(
            subToggle("argon.item.dropped_fast_path", "item_dropped_fast_path", { ItemRenderConfig.droppedFastPath }, { ItemRenderConfig.droppedFastPath = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.item.tumbling_drops", "item_tumbling_drops", { ItemRenderConfig.tumblingDrops }, { ItemRenderConfig.tumblingDrops = it }, OptionImpact.LOW, ApplyEffect.INSTANT),
            subToggle("argon.item.skip_visibility", "item_skip_visibility", { ItemRenderConfig.skipVisibilityChecks }, { ItemRenderConfig.skipVisibilityChecks = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.item.disable_with_shaders", "item_disable_with_shaders", { ItemRenderConfig.disableWithShaders }, { ItemRenderConfig.disableWithShaders = it }, OptionImpact.NONE, ApplyEffect.INSTANT),
            budget
        )

        return featureOption(
            ArgonFeatures.INSTANCED_ITEMS,
            "argon.item.master",
            "argon.item.master.desc",
            children
        ).build()
    }

    private fun createTextOption(): Option<Boolean> {
        val children = listOf<Option<*>>(
            subToggle("argon.text.string_quads", "text_string_quads", { TextConfig.stringQuads }, { TextConfig.stringQuads = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.text.baked_variants", "text_baked_variants", { TextConfig.bakedVariants }, { TextConfig.bakedVariants = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT)
        )

        return featureOption(ArgonFeatures.OPTIMIZE_TEXT_RENDERING, "argon.text.master", "argon.text.master.desc", children).build()
    }

    private fun createLocatorOption(): Option<Boolean> {
        val maxActive = Option.builder<Int>()
            .id("locator_max_active")
            .name(Component.translatable("argon.locator.max_active"))
            .tooltip(Component.translatable("argon.locator.max_active.desc"))
            .control(SliderControl.of(LocatorConfig.maxActive, 1, 32, 1))
            .binding({ LocatorConfig.maxActive }, { LocatorConfig.maxActive = it })
            .defaultValue(Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)))
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val maxQueued = Option.builder<Int>()
            .id("locator_max_queued")
            .name(Component.translatable("argon.locator.max_queued"))
            .tooltip(Component.translatable("argon.locator.max_queued.desc"))
            .control(SliderControl.of(LocatorConfig.maxQueued, 0, 256, 8))
            .binding({ LocatorConfig.maxQueued }, { LocatorConfig.maxQueued = it })
            .defaultValue(128)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.LOW)
            .build()

        val biomeRadius = Option.builder<Int>()
            .id("locator_biome_radius")
            .name(Component.translatable("argon.locator.biome_radius"))
            .tooltip(Component.translatable("argon.locator.biome_radius.desc"))
            .control(SliderControl.of(LocatorConfig.biomeSearchRadius, 1600, 12800, 400))
            .binding({ LocatorConfig.biomeSearchRadius }, { LocatorConfig.biomeSearchRadius = it })
            .defaultValue(6400)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val children = listOf<Option<*>>(
            maxActive,
            maxQueued,
            biomeRadius,
            subToggle("argon.locator.ender_eyes", "locator_ender_eyes", { LocatorConfig.enderEyes }, { LocatorConfig.enderEyes = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.locator.exploration_maps", "locator_exploration_maps", { LocatorConfig.explorationMaps }, { LocatorConfig.explorationMaps = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.locator.dolphin_treasure", "locator_dolphin_treasure", { LocatorConfig.dolphinTreasure }, { LocatorConfig.dolphinTreasure = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.locator.locate_command", "locator_locate_command", { LocatorConfig.locateCommand }, { LocatorConfig.locateCommand = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.locator.locate_biome_command", "locator_locate_biome_command", { LocatorConfig.locateBiomeCommand }, { LocatorConfig.locateBiomeCommand = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.locator.remove_offer", "locator_remove_offer", { LocatorConfig.removeInvalidOffer }, { LocatorConfig.removeInvalidOffer = it }, OptionImpact.NONE, ApplyEffect.INSTANT)
        )

        return featureOption(ArgonFeatures.ASYNC_STRUCTURE_LOCATOR, "argon.locator.master", "argon.locator.master.desc", children).build()
    }

    private fun createAdvancementsOption(): Option<Boolean> {
        val children = listOf<Option<*>>(
            subToggle("argon.adv.inventory_index", "adv_inventory_index", { AdvancementConfig.indexInventoryTrigger }, { AdvancementConfig.indexInventoryTrigger = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.adv.recipe_index", "adv_recipe_index", { AdvancementConfig.indexRecipeTrigger }, { AdvancementConfig.indexRecipeTrigger = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.adv.lazy_context", "adv_lazy_context", { AdvancementConfig.lazyLootContext }, { AdvancementConfig.lazyLootContext = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.adv.skip_saves", "adv_skip_saves", { AdvancementConfig.skipUnchangedSaves }, { AdvancementConfig.skipUnchangedSaves = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.adv.disable_recipes", "adv_disable_recipes", { AdvancementConfig.disableRecipeAdvancements }, { AdvancementConfig.disableRecipeAdvancements = it }, OptionImpact.HIGH, ApplyEffect.RESTART_GAME)
        )

        return featureOption(ArgonFeatures.OPTIMIZE_ADVANCEMENTS, "argon.adv.master", "argon.adv.master.desc", children)
            .turnsOffWith("achiopt", trackedModName("achiopt"))
            .build()
    }

    private fun createChunkLoadingOption(): Option<Boolean> {
        val sendPasses = Option.builder<Int>()
            .id("chunks_send_passes")
            .name(Component.translatable("argon.chunks.send_passes"))
            .tooltip(Component.translatable("argon.chunks.send_passes.desc"))
            .control(SliderControl.of(ChunkLoadConfig.chunkSendPasses, 1, 8, 1))
            .binding({ ChunkLoadConfig.chunkSendPasses }, { ChunkLoadConfig.chunkSendPasses = it })
            .defaultValue(3)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .build()

        val distPasses = Option.builder<Int>()
            .id("chunks_distance_passes")
            .name(Component.translatable("argon.chunks.distance_passes"))
            .tooltip(Component.translatable("argon.chunks.distance_passes.desc"))
            .control(SliderControl.of(ChunkLoadConfig.distanceManagerPasses, 1, 8, 1))
            .binding({ ChunkLoadConfig.distanceManagerPasses }, { ChunkLoadConfig.distanceManagerPasses = it })
            .defaultValue(3)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .build()

        val startRate = Option.builder<Int>()
            .id("chunks_start_rate")
            .name(Component.translatable("argon.chunks.start_rate"))
            .tooltip(Component.translatable("argon.chunks.start_rate.desc"))
            .control(SliderControl.of(ChunkLoadConfig.startChunksPerTick, 9, 256, 1))
            .binding({ ChunkLoadConfig.startChunksPerTick }, { ChunkLoadConfig.startChunksPerTick = it })
            .defaultValue(32)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val maxRate = Option.builder<Int>()
            .id("chunks_max_rate")
            .name(Component.translatable("argon.chunks.max_rate"))
            .tooltip(Component.translatable("argon.chunks.max_rate.desc"))
            .control(SliderControl.of(ChunkLoadConfig.maxChunksPerTick, 16, 256, 4))
            .binding({ ChunkLoadConfig.maxChunksPerTick }, { ChunkLoadConfig.maxChunksPerTick = it })
            .defaultValue(128)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .build()

        val minAck = Option.builder<Int>()
            .id("chunks_min_ack")
            .name(Component.translatable("argon.chunks.min_ack"))
            .tooltip(Component.translatable("argon.chunks.min_ack.desc"))
            .control(SliderControl.of(ChunkLoadConfig.minChunksAfterAck, 9, 256, 1))
            .binding({ ChunkLoadConfig.minChunksAfterAck }, { ChunkLoadConfig.minChunksAfterAck = it })
            .defaultValue(24)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val unackBatches = Option.builder<Int>()
            .id("chunks_unack_batches")
            .name(Component.translatable("argon.chunks.unack_batches"))
            .tooltip(Component.translatable("argon.chunks.unack_batches.desc"))
            .control(SliderControl.of(ChunkLoadConfig.initialUnackBatches, 1, 16, 1))
            .binding({ ChunkLoadConfig.initialUnackBatches }, { ChunkLoadConfig.initialUnackBatches = it })
            .defaultValue(8)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val clientBoost = Option.builder<Int>()
            .id("chunks_client_boost")
            .name(Component.translatable("argon.chunks.client_boost"))
            .tooltip(Component.translatable("argon.chunks.client_boost.desc"))
            .control(SliderControl.of(ChunkLoadConfig.clientBoostPercent, 100, 500, 25))
            .binding({ ChunkLoadConfig.clientBoostPercent }, { ChunkLoadConfig.clientBoostPercent = it })
            .defaultValue(300)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val workers = Option.builder<Int>()
            .id("chunks_workers")
            .name(Component.translatable("argon.chunks.workers"))
            .tooltip(Component.translatable("argon.chunks.workers.desc"))
            .control(SliderControl.of(ChunkLoadConfig.configuredWorkers, 0, 32, 1))
            .binding({ ChunkLoadConfig.configuredWorkers }, { ChunkLoadConfig.setConfiguredWorkers(it) })
            .defaultValue(0)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .build()

        val compression = Option.builder<Int>()
            .id("chunks_compression")
            .name(Component.translatable("argon.chunks.compression"))
            .tooltip(Component.translatable("argon.chunks.compression.desc"))
            .control(SliderControl.of(ChunkLoadConfig.compressionLevel, 1, 9, 1))
            .binding({ ChunkLoadConfig.compressionLevel }, { ChunkLoadConfig.compressionLevel = it })
            .defaultValue(1)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val rates = Option.subSection(
            "chunks_sec_rates",
            Component.translatable("argon.section.chunks_rates"),
            sendPasses,
            distPasses,
            startRate,
            maxRate,
            minAck,
            unackBatches,
            clientBoost,
            workers,
            compression,
            defaultExpanded = false
        )

        val toggles = Option.subSection(
            "chunks_sec_behavior",
            Component.translatable("argon.section.chunks_behavior"),
            subToggle("argon.chunks.priority", "chunks_priority", { ChunkLoadConfig.chunkPriority }, { ChunkLoadConfig.chunkPriority = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.chunks.network_adapt", "chunks_network_adapt", { ChunkLoadConfig.networkAdaptation }, { ChunkLoadConfig.networkAdaptation = it }, OptionImpact.LOW, ApplyEffect.INSTANT),
            subToggle("argon.chunks.fair_share", "chunks_fair_share", { ChunkLoadConfig.fairShare }, { ChunkLoadConfig.fairShare = it }, OptionImpact.LOW, ApplyEffect.INSTANT),
            subToggle("argon.chunks.parallel_tasks", "chunks_parallel_tasks", { ChunkLoadConfig.parallelStatusTasks }, { ChunkLoadConfig.parallelStatusTasks = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.chunks.velocity_cone", "chunks_velocity_cone", { ChunkLoadConfig.velocityConeScheduler }, { ChunkLoadConfig.velocityConeScheduler = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.chunks.adaptive_gov", "chunks_adaptive_gov", { ChunkLoadConfig.adaptiveGovernor }, { ChunkLoadConfig.adaptiveGovernor = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.chunks.client_pacing", "chunks_client_pacing", { ChunkLoadConfig.clientPacing }, { ChunkLoadConfig.clientPacing = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.chunks.prefer_p_cores", "chunks_prefer_p_cores", { ChunkLoadConfig.preferPCores }, { ChunkLoadConfig.preferPCores = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.chunks.fast_saving", "chunks_fast_saving", { ChunkLoadConfig.fastAsyncSaving }, { ChunkLoadConfig.fastAsyncSaving = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.chunks.skip_light", "chunks_skip_light", { ChunkLoadConfig.skipLightWait }, { ChunkLoadConfig.skipLightWait = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.chunks.skip_sync", "chunks_skip_sync", { ChunkLoadConfig.skipSendSync }, { ChunkLoadConfig.skipSendSync = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.chunks.compat", "chunks_compat", { ChunkLoadConfig.compatibilityMode }, { ChunkLoadConfig.compatibilityMode = it }, OptionImpact.NONE, ApplyEffect.INSTANT),
            defaultExpanded = false,
            columns = 2
        )

        return featureOption(ArgonFeatures.FAST_CHUNK_LOADING, "argon.chunks.master", "argon.chunks.master.desc", listOf(rates, toggles)).build()
    }

    private fun createPregenOption(): Option<Boolean> {
        val batchSize = Option.builder<Int>()
            .id("pregen_batch_size")
            .name(Component.translatable("argon.pregen.batch_size"))
            .tooltip(Component.translatable("argon.pregen.batch_size.desc"))
            .control(SliderControl.of(PregenConfig.batchSizeBlocks, 256, 4096, 128))
            .binding({ PregenConfig.batchSizeBlocks }, { PregenConfig.batchSizeBlocks = it })
            .defaultValue(PregenConfig.DEFAULT_BATCH_SIZE)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .build()

        val threads = Option.builder<Int>()
            .id("pregen_threads")
            .name(Component.translatable("argon.pregen.threads"))
            .tooltip(Component.translatable("argon.pregen.threads.desc"))
            .control(SliderControl.of(PregenConfig.threads, 0, 32, 1))
            .binding({ PregenConfig.threads }, { PregenConfig.threads = it })
            .defaultValue(0)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.HIGH)
            .build()

        val children = listOf<Option<*>>(
            batchSize,
            threads,
            subToggle("argon.pregen.parallel_steps", "pregen_parallel_steps", { PregenConfig.parallelSteps }, { PregenConfig.parallelSteps = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.pregen.skip_existing", "pregen_skip_existing", { PregenConfig.skipExistingChunks }, { PregenConfig.skipExistingChunks = it }, OptionImpact.LOW, ApplyEffect.INSTANT),
            subToggle("argon.pregen.release_memory", "pregen_release_memory", { PregenConfig.releaseMemoryEachBatch }, { PregenConfig.releaseMemoryEachBatch = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT)
        )

        return featureOption(ArgonFeatures.WORLD_PREGENERATOR, "argon.pregen.master", "argon.pregen.master.desc", children).build()
    }

    private fun createResourcePacksOption(): Option<Boolean> {
        val children = listOf<Option<*>>(
            subToggle("argon.pack.zip_index", "pack_zip_index", { PackConfig.zipIndex }, { PackConfig.zipIndex = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.pack.fast_fonts", "pack_fast_fonts", { PackConfig.fastFonts }, { PackConfig.fastFonts = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.pack.parallel_mipmaps", "pack_parallel_mipmaps", { PackConfig.parallelMipmaps }, { PackConfig.parallelMipmaps = it }, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            subToggle("argon.pack.skip_fade", "pack_skip_fade", { PackConfig.skipLoadingFade }, { PackConfig.skipLoadingFade = it }, OptionImpact.LOW, ApplyEffect.INSTANT),
            subToggle("argon.pack.keep_selected", "pack_keep_selected", { PackConfig.keepSelectedPacks }, { PackConfig.keepSelectedPacks = it }, OptionImpact.LOW, ApplyEffect.INSTANT)
        )

        return featureOption(ArgonFeatures.FAST_RESOURCE_PACKS, "argon.pack.master", "argon.pack.master.desc", children).build()
    }

    private fun createStartupOption(): Option<Boolean> {
        val children = listOf<Option<*>>(
            subToggle("argon.startup.reload_workers", "startup_reload_workers", { StartupConfig.dedicatedReloadPool }, { StartupConfig.dedicatedReloadPool = it }, OptionImpact.HIGH, ApplyEffect.RESTART_GAME),
            subToggle("argon.startup.lookup_cache", "startup_lookup_cache", { StartupConfig.resourceLookupCache }, { StartupConfig.resourceLookupCache = it }, OptionImpact.HIGH, ApplyEffect.INSTANT),
            subToggle("argon.startup.state_lookup", "startup_state_lookup", { StartupConfig.fastStateLookup }, { StartupConfig.fastStateLookup = it }, OptionImpact.MEDIUM, ApplyEffect.RESTART_GAME),
            subToggle("argon.startup.timer", "startup_timer", { StartupConfig.showStartupTime }, { StartupConfig.showStartupTime = it }, OptionImpact.NONE, ApplyEffect.INSTANT)
        )

        return featureOption(ArgonFeatures.FAST_STARTUP, "argon.startup.master", "argon.startup.master.desc", children).build()
    }

    private fun subToggle(
        keyPrefix: String,
        id: String,
        getter: () -> Boolean,
        setter: (Boolean) -> Unit,
        impact: OptionImpact,
        effect: ApplyEffect
    ): Option<Boolean> {
        val builder = Option.builder<Boolean>()
            .id(id)
            .name(Component.translatable(keyPrefix))
            .tooltip(Component.translatable("$keyPrefix.desc"))
            .control(TickBoxControl.toggle(getter()))
            .binding(getter, setter)
            .applyEffect(effect)
            .impact(impact)
        if (effect == ApplyEffect.RESTART_GAME) {
            builder.flag(OptionFlag.REQUIRES_GAME_RESTART)
        } else if (effect == ApplyEffect.RELOAD_CHUNKS) {
            builder.flag(OptionFlag.REQUIRES_RENDERER_RELOAD)
        }
        return builder.build()
    }

    private fun createStaticPropsOption(): Option<Boolean> {
        val renderDist = Option.builder<Int>()
            .id("static_props_distance")
            .name(Component.translatable("argon.props.render_distance"))
            .tooltip(Component.translatable("argon.props.render_distance.desc"))
            .control(SliderControl.of(BlockEntityConfig.BLOCK_ENTITY_RENDER_DISTANCE.value, 16, 256, 8))
            .binding(
                { BlockEntityConfig.BLOCK_ENTITY_RENDER_DISTANCE.value },
                {
                    BlockEntityConfig.BLOCK_ENTITY_RENDER_DISTANCE.value = it
                }
            )
            .defaultValue(64)
            .applyEffect(ApplyEffect.INSTANT)
            .impact(OptionImpact.MEDIUM)
            .build()

        val containers = Option.subSection(
            "be_sec_containers",
            Component.translatable("argon.section.be_containers"),
            propToggle("chests", BlockEntityConfig.OPTIMISED_CHESTS, OptionImpact.HIGH),
            propToggle("shulkers", BlockEntityConfig.OPTIMISED_SHULKER_BOXES, OptionImpact.HIGH),
            propToggle("shulker_culling", BlockEntityConfig.SHULKER_BOX_BLOCK_STATE_CULLING, OptionImpact.MEDIUM),
            propToggle("pots", BlockEntityConfig.OPTIMISED_DECORATED_POTS, OptionImpact.MEDIUM),
            propToggle("shelves", BlockEntityConfig.OPTIMISED_SHELVES, OptionImpact.LOW),
            propToggle("vaults", BlockEntityConfig.OPTIMISED_VAULTS, OptionImpact.LOW),
            defaultExpanded = false,
            columns = 2
        )

        val decor = Option.subSection(
            "be_sec_decor",
            Component.translatable("argon.section.be_decor"),
            propToggle("banners", BlockEntityConfig.OPTIMISED_BANNERS, OptionImpact.MEDIUM),
            propToggle("bells", BlockEntityConfig.OPTIMISED_BELLS, OptionImpact.MEDIUM),
            propToggle("signs", BlockEntityConfig.OPTIMISED_SIGNS, OptionImpact.HIGH),
            propToggle("sign_text_culling", BlockEntityConfig.SIGN_TEXT_CULLING, OptionImpact.MEDIUM, ApplyEffect.INSTANT),
            propToggle("lecterns", BlockEntityConfig.OPTIMISED_LECTERNS, OptionImpact.LOW),
            propToggle("skulls", BlockEntityConfig.OPTIMISED_SKULLS, OptionImpact.HIGH),
            propToggle("custom_skulls", BlockEntityConfig.CUSTOM_SKULLS, OptionImpact.MEDIUM),
            propToggle("copper_golems", BlockEntityConfig.OPTIMISED_COPPER_GOLEMS, OptionImpact.MEDIUM),
            propToggle("beds", BlockEntityConfig.OPTIMISED_BEDS, OptionImpact.LOW),
            //? if >=26.3 {
            propToggle("cushions", BlockEntityConfig.OPTIMISED_CUSHIONS, OptionImpact.MEDIUM),
            //?}
            propToggle("campfires", BlockEntityConfig.OPTIMISED_CAMPFIRES, OptionImpact.LOW),
            propToggle("beacons", BlockEntityConfig.OPTIMISED_BEACONS, OptionImpact.LOW),
            propToggle("spawners", BlockEntityConfig.OPTIMISED_SPAWNERS, OptionImpact.LOW),
            propToggle("brushables", BlockEntityConfig.OPTIMISED_BRUSHABLES, OptionImpact.LOW),
            defaultExpanded = false,
            columns = 2
        )

        val lightingAndCompat = Option.subSection(
            "be_sec_lighting",
            Component.translatable("argon.section.be_lighting"),
            propToggle("chest_ao", BlockEntityConfig.CHEST_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("shulker_ao", BlockEntityConfig.SHULKER_BOX_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("banner_ao", BlockEntityConfig.BANNER_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("bell_ao", BlockEntityConfig.BELL_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("sign_ao", BlockEntityConfig.SIGN_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("pot_ao", BlockEntityConfig.DECORATED_POT_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("lectern_ao", BlockEntityConfig.LECTERN_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("skull_ao", BlockEntityConfig.SKULL_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("copper_golem_ao", BlockEntityConfig.COPPER_GOLEM_AMBIENT_OCCLUSION, OptionImpact.LOW),
            propToggle("bed_ao", BlockEntityConfig.BED_AMBIENT_OCCLUSION, OptionImpact.LOW),
            //? if >=26.3 {
            propToggle("cushion_ao", BlockEntityConfig.CUSHION_AMBIENT_OCCLUSION, OptionImpact.LOW),
            //?}
            propToggle("inner_faces", BlockEntityConfig.MODEL_OPTIMIZATION, OptionImpact.MEDIUM),
            propToggle("cullfaces", BlockEntityConfig.GENERATE_CULLFACES, OptionImpact.MEDIUM),
            propToggle("pipez", BlockEntityConfig.OPTIMISED_PIPEZ_PIPES, OptionImpact.MEDIUM),
            propToggle("emf_compat", BlockEntityConfig.EMF_COMPAT, OptionImpact.NONE),
            propToggle("vanillin_compat", BlockEntityConfig.VANILLIN_COMPAT, OptionImpact.NONE),
            defaultExpanded = false,
            columns = 2
        )

        return featureOption(ArgonFeatures.OPTIMIZE_BLOCK_ENTITIES, "argon.props.master", "argon.props.master.desc", listOf(renderDist, containers, decor, lightingAndCompat)).build()
    }

    private fun propToggle(
        key: String,
        option: BlockEntityOption<Boolean>,
        impact: OptionImpact,
        effect: ApplyEffect = ApplyEffect.RELOAD_CHUNKS
    ): Option<Boolean> {
        val builder = Option.builder<Boolean>()
            .id("prop_$key")
            .name(Component.translatable("argon.props.$key"))
            .tooltip(Component.translatable("argon.props.$key.desc"))
            .control(TickBoxControl.toggle(option.value))
            .binding(
                { option.value },
                {
                    option.value = it
                }
            )
            .applyEffect(effect)
            .impact(impact)
        if (effect == ApplyEffect.RELOAD_CHUNKS) {
            builder.flag(OptionFlag.REQUIRES_RENDERER_RELOAD)
        }
        return builder.build()
    }

    private fun toBadge(kind: FeatureBadge, featureId: String): Badge? = when (kind) {
        FeatureBadge.NONE -> null
        FeatureBadge.DEV -> Badge.dev()
        FeatureBadge.BETA -> Badge.beta()
        FeatureBadge.NEW -> if (UiConfig.shouldShowNewBadge(featureId)) Badge.newFeature() else null
        FeatureBadge.EXP -> Badge.exp()
        FeatureBadge.ERROR -> Badge.error()
    }
}
