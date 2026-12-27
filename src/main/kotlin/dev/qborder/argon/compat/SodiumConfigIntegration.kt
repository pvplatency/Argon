package dev.qborder.argon.compat

import dev.qborder.argon.gui.screens.ConfigScreen
import dev.qborder.argon.util.ScreenUtil
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier

class SodiumConfigIntegration : ConfigEntryPoint {
    override fun registerConfigLate(builder: ConfigBuilder) {
        builder.registerOwnModOptions()
            .setIcon(Identifier.fromNamespaceAndPath("argon", "textures/icon-only.png"))
            .addPage(
                builder.createExternalPage()
                    .setName(Component.translatable("argon.sodium.open_config"))
                    .setScreenConsumer { current ->
                        ScreenUtil.open(ConfigScreen(current))
                    }
            )
    }
}
