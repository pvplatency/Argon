package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.options.InfoControl
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.options.OptionPage
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.network.chat.Component

object AboutPage {

    private val modVersion: String by lazy {
        FabricLoader.getInstance()
            .getModContainer("argon")
            .map { it.metadata.version.friendlyString }
            .orElse("?")
    }

    fun create(): OptionPage {
        val info = OptionGroup.builder()
            .name(Component.translatable("argon.group.mod_info"))
            .option(
                Option.builder<String>()
                    .id("about_mod_name")
                    .name(Component.translatable("argon.about.mod_name"))
                    .control(InfoControl.of("Argon"))
                    .binding({ "Argon" }, {})
                    .build()
            )
            .option(
                Option.builder<String>()
                    .id("about_mod_version")
                    .name(Component.translatable("argon.about.version"))
                    .control(InfoControl.of(modVersion))
                    .binding({ modVersion }, {})
                    .build()
            )
            .option(
                Option.builder<String>()
                    .id("about_mod_author")
                    .name(Component.translatable("argon.about.author"))
                    .control(InfoControl.of("qborder"))
                    .binding({ "qborder" }, {})
                    .build()
            )
            .build()

        val loader = FabricLoader.getInstance()
        val status = OptionGroup.builder()
            .name(Component.translatable("argon.group.mod_status"))
            .option(statusRow("about_status_moreculling", "moreculling", "argon.status_list.moreculling", "argon.status_list.paused", "argon.status_list.not_loaded", loader))
            .option(statusRow("about_status_achiopt", "achiopt", "argon.status_list.achiopt", "argon.status_list.paused", "argon.status_list.not_loaded", loader))
            .option(statusRow("about_status_sodium", "sodium", "argon.status_list.sodium", "argon.status_list.detected", "argon.status_list.not_loaded", loader))
            .option(statusRow("about_status_iris", "iris", "argon.status_list.iris", "argon.status_list.detected", "argon.status_list.not_loaded", loader))
            .option(statusRow("about_status_immediatelyfast", "immediatelyfast", "argon.status_list.immediatelyfast", "argon.status_list.detected", "argon.status_list.not_loaded", loader))
            .option(statusRow("about_status_vanillin", "vanillin", "argon.status_list.vanillin", "argon.status_list.detected", "argon.status_list.not_loaded", loader))
            .option(statusRow("about_status_emf", "entity_model_features", "argon.status_list.emf", "argon.status_list.detected", "argon.status_list.not_loaded", loader))
            .build()

        return OptionPage.builder()
            .name(Component.translatable("argon.page.about"))
            .groups(info, status)
            .build()
    }

    private fun statusRow(
        id: String,
        modId: String,
        nameKey: String,
        loadedKey: String,
        absentKey: String,
        loader: FabricLoader
    ): Option<String> {
        val loaded = loader.isModLoaded(modId)
        val value = Component.translatable(if (loaded) loadedKey else absentKey).string
        return Option.builder<String>()
            .id(id)
            .name(Component.translatable(nameKey))
            .control(InfoControl.of(value))
            .binding({ value }, {})
            .build()
    }
}
