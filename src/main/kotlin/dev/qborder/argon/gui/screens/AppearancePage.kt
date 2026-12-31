package dev.qborder.argon.gui.screens

import dev.qborder.argon.cfg.ApplyEffect
import dev.qborder.argon.cfg.UiConfig
import dev.qborder.argon.gui.options.AccentSwatchControl
import dev.qborder.argon.gui.options.ActionControl
import dev.qborder.argon.gui.options.CyclingControl
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.options.OptionPage
import dev.qborder.argon.gui.options.SliderControl
import dev.qborder.argon.gui.options.TickBoxControl
import dev.qborder.argon.gui.render.Colors
import net.minecraft.network.chat.Component

object AppearancePage {

    fun create(onResetAll: () -> Unit): OptionPage {
        val blurModeOption = Option.builder<String>()
            .id("ui_blur_mode")
            .name(Component.translatable("argon.option.ui.blur_mode.name"))
            .tooltip(Component.translatable("argon.option.ui.blur_mode.desc"))
            .control(
                CyclingControl.of(UiConfig.blurMode, listOf("off", "vanilla", "gaussian", "liquid_glass")) {
                    Component.translatable("argon.option.ui.blur_mode.$it").string
                }
            )
            .binding({ UiConfig.blurMode }, { UiConfig.blurMode = it })
            .applyEffect(ApplyEffect.INSTANT)
            .build()

        val layout = OptionGroup.builder()
            .name(Component.translatable("argon.group.layout"))
            .option(
                Option.builder<String>()
                    .id("ui_nav_style")
                    .name(Component.translatable("argon.option.ui.nav_style.name"))
                    .tooltip(Component.translatable("argon.option.ui.nav_style.desc"))
                    .control(
                        CyclingControl.of(UiConfig.navStyle, listOf("topbar", "sidebar")) {
                            Component.translatable("argon.option.ui.nav_style.$it").string
                        }
                    )
                    .binding({ UiConfig.navStyle }, { UiConfig.navStyle = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .option(
                Option.builder<String>()
                    .id("ui_search_style")
                    .name(Component.translatable("argon.option.ui.search_style.name"))
                    .tooltip(Component.translatable("argon.option.ui.search_style.desc"))
                    .control(
                        CyclingControl.of(UiConfig.searchStyle, listOf("header", "floating")) {
                            Component.translatable("argon.option.ui.search_style.$it").string
                        }
                    )
                    .binding({ UiConfig.searchStyle }, { UiConfig.searchStyle = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("ui_inline_desc")
                    .name(Component.translatable("argon.option.ui.inline_desc.name"))
                    .tooltip(Component.translatable("argon.option.ui.inline_desc.desc"))
                    .control(TickBoxControl.of(UiConfig.showInlineDesc))
                    .binding({ UiConfig.showInlineDesc }, { UiConfig.showInlineDesc = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .option(blurModeOption)
            .option(
                Option.builder<String>()
                    .id("ui_accent_preset")
                    .name(Component.translatable("argon.option.ui.accent_preset.name"))
                    .tooltip(Component.translatable("argon.option.ui.accent_preset.desc"))
                    .control(AccentSwatchControl.of(UiConfig.accentPreset) { Colors.applyPreset(it) })
                    .binding({ UiConfig.accentPreset }, { UiConfig.accentPreset = it; Colors.applyPreset(it) })
                    .defaultValue("argon")
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .option(
                Option.builder<Int>()
                    .id("ui_blur_radius")
                    .name(Component.translatable("argon.option.ui.blur_radius.name"))
                    .tooltip(Component.translatable("argon.option.ui.blur_radius.desc"))
                    .control(SliderControl.of(UiConfig.blurRadius, 4, 24, 1))
                    .binding({ UiConfig.blurRadius }, { UiConfig.blurRadius = it })
                    .enabled { blurModeOption.value == "gaussian" || blurModeOption.value == "liquid_glass" }
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("ui_debug_logs")
                    .name(Component.translatable("argon.option.ui.debug_logs.name"))
                    .tooltip(Component.translatable("argon.option.ui.debug_logs.desc"))
                    .control(TickBoxControl.of(UiConfig.debugLogs))
                    .binding({ UiConfig.debugLogs }, { UiConfig.debugLogs = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .build()

        val buttons = OptionGroup.builder()
            .name(Component.translatable("argon.group.buttons"))
            .option(
                Option.builder<Boolean>()
                    .id("ui_btn_title")
                    .name(Component.translatable("argon.option.ui.btn_title.name"))
                    .tooltip(Component.translatable("argon.option.ui.btn_title.desc"))
                    .control(TickBoxControl.of(UiConfig.showBtnTitle))
                    .binding({ UiConfig.showBtnTitle }, { UiConfig.showBtnTitle = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("ui_btn_pause")
                    .name(Component.translatable("argon.option.ui.btn_pause.name"))
                    .tooltip(Component.translatable("argon.option.ui.btn_pause.desc"))
                    .control(TickBoxControl.of(UiConfig.showBtnPause))
                    .binding({ UiConfig.showBtnPause }, { UiConfig.showBtnPause = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("ui_btn_video_settings")
                    .name(Component.translatable("argon.option.ui.btn_video_settings.name"))
                    .tooltip(Component.translatable("argon.option.ui.btn_video_settings.desc"))
                    .control(TickBoxControl.of(UiConfig.showBtnVideoSettings))
                    .binding({ UiConfig.showBtnVideoSettings }, { UiConfig.showBtnVideoSettings = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .build()

        val watermarks = OptionGroup.builder()
            .name(Component.translatable("argon.group.watermarks"))
            .option(
                Option.builder<Boolean>()
                    .id("ui_watermark_title")
                    .name(Component.translatable("argon.option.ui.watermark_title.name"))
                    .tooltip(Component.translatable("argon.option.ui.watermark_title.desc"))
                    .control(TickBoxControl.of(UiConfig.showWatermarkTitle))
                    .binding({ UiConfig.showWatermarkTitle }, { UiConfig.showWatermarkTitle = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .option(
                Option.builder<Boolean>()
                    .id("ui_watermark_pause")
                    .name(Component.translatable("argon.option.ui.watermark_pause.name"))
                    .tooltip(Component.translatable("argon.option.ui.watermark_pause.desc"))
                    .control(TickBoxControl.of(UiConfig.showWatermarkPause))
                    .binding({ UiConfig.showWatermarkPause }, { UiConfig.showWatermarkPause = it })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .build()

        val reset = OptionGroup.builder()
            .name(Component.translatable("argon.group.reset"))
            .option(
                Option.builder<Boolean>()
                    .id("ui_reset_defaults")
                    .name(Component.translatable("argon.option.ui.reset_defaults.name"))
                    .tooltip(Component.translatable("argon.option.ui.reset_defaults.desc"))
                    .control(ActionControl.of(Component.translatable("argon.option.ui.reset_defaults.btn"), onResetAll))
                    .binding({ false }, { })
                    .applyEffect(ApplyEffect.INSTANT)
                    .build()
            )
            .build()

        return OptionPage.builder()
            .name(Component.translatable("argon.page.appearance"))
            .groups(layout, buttons, watermarks, reset)
            .build()
    }
}
