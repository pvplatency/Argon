package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.mixin.ScreenAccessor
import dev.qborder.argon.startup.StartupTimer
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.StringWidget
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.network.chat.Component

object CreditText {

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

    private const val LINE_HEIGHT = 12
    private const val BOTTOM_MARGIN_TITLE = 20
    private const val BOTTOM_MARGIN_PAUSE = 10

    fun addToTitleScreen(screen: TitleScreen) {
        val text = buildCreditText(showVersion = true)
        val existingCount = countBottomRightWidgets(screen)
        val y = screen.height - (BOTTOM_MARGIN_TITLE + existingCount * LINE_HEIGHT)
        (screen as ScreenAccessor).`argon$addRenderableWidget`(createTextWidget(screen, text, y))
    }

    fun addToPauseScreen(screen: PauseScreen) {
        val text = buildCreditText(showVersion = false)
        val existingCount = countBottomRightWidgets(screen)
        val y = screen.height - (BOTTOM_MARGIN_PAUSE + existingCount * LINE_HEIGHT)
        (screen as ScreenAccessor).`argon$addRenderableWidget`(createTextWidget(screen, text, y))
    }

    fun addStartupTime(screen: TitleScreen) {
        val label = StartupTimer.getLabel() ?: return
        val font = Minecraft.getInstance().font
        val text = Component.literal(label).withStyle { it.withColor(0xAAAAAA) }
        val width = font.width(text)
        val y = screen.height - BOTTOM_MARGIN_TITLE
        (screen as ScreenAccessor).`argon$addRenderableWidget`(StringWidget(4, y, width, 10, text, font))
    }

    private fun countBottomRightWidgets(screen: Screen): Int {
        val screenWidth = screen.width
        val rightMargin = 100
        val bottomMargin = 50

        return screen.children().count { widget ->
            if (widget !is StringWidget) return@count false
            val isRightAligned = widget.getX() >= screenWidth - rightMargin
            val isBottomAligned = widget.getY() >= screen.height - bottomMargin
            isRightAligned && isBottomAligned
        }
    }

    private fun createTextWidget(screen: Screen, text: Component, y: Int): StringWidget {
        val font = Minecraft.getInstance().font
        val width = font.width(text)
        val x = screen.width - width - 2
        return StringWidget(x, y, width, 10, text, font)
    }

    private fun buildCreditText(showVersion: Boolean): Component {
        val base = Component.empty()
            .append(Component.literal("Argon").withStyle { it.withColor(Colors.THEME and 0x00FFFFFF) })
            .append(Component.literal(" by $modAuthor"))
        return if (showVersion) base.append(Component.literal(" ($modVersion)")) else base
    }
}
