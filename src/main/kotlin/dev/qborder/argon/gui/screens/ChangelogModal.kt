package dev.qborder.argon.gui.screens

import dev.qborder.argon.cfg.Category
import dev.qborder.argon.cfg.Feature
import dev.qborder.argon.cfg.FeatureBadge
import dev.qborder.argon.cfg.FeatureRegistry
import dev.qborder.argon.cfg.OptionImpact
import dev.qborder.argon.cfg.UiConfig
import dev.qborder.argon.gui.widgets.Badge
import dev.qborder.argon.gui.widgets.Modal
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.network.chat.Component

object ChangelogModal {

    private var testFeaturesRegistered = false

    val currentVersion: String by lazy {
        FabricLoader.getInstance()
            .getModContainer("argon")
            .map { it.metadata.version.friendlyString }
            .orElse("?")
    }

    fun ensureTestFeatures() {
        if (testFeaturesRegistered || !UiConfig.debugLogs) return
        testFeaturesRegistered = true
        val defs = listOf(
            "test_new_alpha" to OptionImpact.LOW,
            "test_new_beta" to OptionImpact.MEDIUM,
            "test_new_gamma" to OptionImpact.HIGH
        )
        for ((id, impact) in defs) {
            if (FeatureRegistry.get(id) != null) continue
            Feature.define(id, Category.MISC)
                .defaultVal(false)
                .impact(impact)
                .badge(FeatureBadge.NEW)
                .register()
        }
    }

    fun buildNewFeatureEntries(): List<Modal.ChangelogEntry> {
        ensureTestFeatures()
        return FeatureRegistry.all()
            .filter { it.badge() == FeatureBadge.NEW }
            .filter { UiConfig.debugLogs || !it.id().startsWith("test_") }
            .filter { UiConfig.isNewBadgeActive(it.id()) }
            .map { feature ->
                Modal.ChangelogEntry(
                    kind = Modal.ChangeKind.ADDED,
                    title = Component.translatable(feature.nameKey()),
                    description = Component.translatable(feature.summaryKey()),
                    badge = Badge.newFeature()
                )
            }
    }

    fun shouldShowOnOpen(): Boolean {
        return currentVersion != "?" &&
            UiConfig.lastSeenVersion != currentVersion &&
            buildNewFeatureEntries().isNotEmpty()
    }

    fun markSeen() {
        if (currentVersion == "?" || UiConfig.lastSeenVersion == currentVersion) return
        UiConfig.lastSeenVersion = currentVersion
        UiConfig.save()
    }

    fun createModal(onDismiss: (() -> Unit)? = null): Modal {
        return Modal.changelog(
            version = currentVersion,
            entries = buildNewFeatureEntries(),
            onDismiss = onDismiss
        )
    }
}
