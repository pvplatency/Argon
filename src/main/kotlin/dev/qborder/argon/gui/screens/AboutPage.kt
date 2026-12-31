package dev.qborder.argon.gui.screens

import com.mojang.blaze3d.systems.RenderSystem
//? if >=26.3 {
import com.mojang.blaze3d.Blaze3D
//?} else {
/*import net.minecraft.util.Util
*///?}
import dev.qborder.argon.blockentity.compat.ModCompat
import dev.qborder.argon.cfg.ArgonLog
import dev.qborder.argon.cfg.FeatureRegistry
import dev.qborder.argon.gui.options.ActionControl
import dev.qborder.argon.gui.options.InfoControl
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.options.OptionPage
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.SharedConstants
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import java.net.URI

object AboutPage {

    private const val COPY_FLASH_MS = 1200L
    private var copyFlashUntil = 0L

    private val modVersion: String by lazy {
        FabricLoader.getInstance()
            .getModContainer("argon")
            .map { it.metadata.version.friendlyString }
            .orElse("?")
    }

    private val modAuthor: String by lazy {
        FabricLoader.getInstance()
            .getModContainer("argon")
            .flatMap { it.metadata.authors.firstOrNull()?.let { person -> java.util.Optional.of(person.name) } ?: java.util.Optional.empty() }
            .orElse("?")
    }

    private fun contactUrl(key: String): String? {
        return FabricLoader.getInstance()
            .getModContainer("argon")
            .flatMap { it.metadata.contact.get(key) }
            .orElse(null)
    }

    fun create(onShowWhatsNew: () -> Unit = {}): OptionPage {
        val loader = FabricLoader.getInstance()
        val devInfo = try {
            RenderSystem.getDevice().deviceInfo
        } catch (_: Throwable) {
            null
        }
        val backend = devInfo?.backendName() ?: "?"
        val gpuName = devInfo?.name() ?: "?"
        val javaVersion = System.getProperty("java.version") ?: "?"

        val infoBuilder = OptionGroup.builder()
            .name(Component.translatable("argon.group.mod_info"))
            .columns(2)
            .option(infoRow("about_mod_version", "argon.about.version", modVersion))
            .option(infoRow("about_mod_author", "argon.about.author", modAuthor))
            .option(infoRow("about_backend", "argon.about.backend", backend))
            .option(infoRow("about_java", "argon.about.java", javaVersion))

        contactUrl("sources")?.let { url ->
            infoBuilder.option(linkRow("about_sources", "argon.about.sources", url))
        }
        contactUrl("issues")?.let { url ->
            infoBuilder.option(linkRow("about_issues", "argon.about.issues", url))
        }

        infoBuilder.option(
            Option.builder<Boolean>()
                .id("about_copy_support")
                .name(Component.translatable("argon.about.copy_support"))
                .tooltip(Component.translatable("argon.about.copy_support.desc"))
                .control(
                    ActionControl.dynamic(
                        labelProvider = {
                            if (System.currentTimeMillis() < copyFlashUntil) {
                                Component.translatable("argon.about.copy_support.copied")
                            } else {
                                Component.translatable("argon.about.copy_support.btn")
                            }
                        },
                        onClick = {
                            copySupportInfo(loader, backend, gpuName)
                            copyFlashUntil = System.currentTimeMillis() + COPY_FLASH_MS
                        }
                    )
                )
                .binding({ false }, { })
                .build()
        )
        infoBuilder.option(
            Option.builder<Boolean>()
                .id("about_whats_new")
                .name(Component.translatable("argon.about.whats_new"))
                .tooltip(Component.translatable("argon.about.whats_new.desc"))
                .control(ActionControl.of(Component.translatable("argon.about.whats_new.btn")) {
                    onShowWhatsNew()
                })
                .binding({ false }, { })
                .build()
        )

        val groups = mutableListOf(infoBuilder.build())
        val activeMods = ModCompat.loadedTrackedMods()
        if (activeMods.isNotEmpty()) {
            val statusBuilder = OptionGroup.builder()
                .name(Component.translatable("argon.group.mod_status"))
                .columns(2)
            for (mod in activeMods) {
                val ver = loader.getModContainer(mod.modId()).map { it.metadata.version.friendlyString }.orElse(null)
                val baseKey = if (mod.pausesOverlap()) "argon.status_list.paused" else "argon.status_list.detected"
                val baseText = Component.translatable(baseKey).string
                val value = if (ver != null) "$baseText (v$ver)" else baseText
                statusBuilder.option(
                    Option.builder<String>()
                        .id("about_status_${mod.id()}")
                        .name(Component.translatable(mod.nameKey()))
                        .control(InfoControl.of(value))
                        .binding({ value }, { })
                        .build()
                )
            }
            groups.add(statusBuilder.build())
        }

        return OptionPage.builder()
            .name(Component.translatable("argon.page.about"))
            .groups(*groups.toTypedArray())
            .build()
    }

    private fun linkRow(id: String, nameKey: String, url: String): Option<Boolean> {
        return Option.builder<Boolean>()
            .id(id)
            .name(Component.translatable(nameKey))
            .control(ActionControl.of(Component.translatable("argon.about.open")) { openUrl(url) })
            .binding({ false }, { })
            .build()
    }

    private fun openUrl(url: String) {
        try {
            val uri = URI.create(url)
            //? if >=26.3 {
            Blaze3D.openUri(uri)
            //?} else {
            /*Util.getPlatform().openUri(uri)
            *///?}
        } catch (t: Throwable) {
            ArgonLog.warn("failed opening url {} ({})", url, t.message)
        }
    }

    private fun infoRow(id: String, nameKey: String, value: String): Option<String> {
        return Option.builder<String>()
            .id(id)
            .name(Component.translatable(nameKey))
            .control(InfoControl.of(value))
            .binding({ value }, { })
            .build()
    }

    private fun copySupportInfo(loader: FabricLoader, backend: String, gpuName: String) {
        val sb = StringBuilder()
        sb.append("Argon: ").append(modVersion).append('\n')
        sb.append("Minecraft: ").append(SharedConstants.getCurrentVersion().name()).append('\n')
        sb.append("Java: ").append(System.getProperty("java.version")).append('\n')
        sb.append("Graphics API: ").append(backend).append('\n')
        sb.append("GPU: ").append(gpuName).append('\n')
        sb.append("Tracked mods:\n")
        for (mod in ModCompat.loadedTrackedMods()) {
            val ver = loader.getModContainer(mod.modId()).map { it.metadata.version.friendlyString }.orElse("?")
            sb.append("  - ").append(mod.modId()).append(' ').append(ver).append('\n')
        }
        sb.append("Non-default features:\n")
        var anyNonDefault = false
        for (feature in FeatureRegistry.all()) {
            if (feature.isEnabled != feature.defaultVal()) {
                anyNonDefault = true
                sb.append("  - ").append(feature.id()).append('=').append(feature.isEnabled).append('\n')
            }
        }
        if (!anyNonDefault) {
            sb.append("  - none\n")
        }
        Minecraft.getInstance().keyboardHandler.setClipboard(sb.toString())
    }
}
