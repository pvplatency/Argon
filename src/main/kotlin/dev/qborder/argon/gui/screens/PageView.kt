package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.options.OptionPage
import net.minecraft.network.chat.Component

class PageView(
    val title: Component,
    val pages: List<OptionPage>
) {
    var activePage: Int = 0
    var scrollOffset: Float = 0f
    var targetScroll: Float = 0f
    val pageScrolls: MutableMap<Int, Pair<Float, Float>> = mutableMapOf()
    var tabIndicatorY: Float = 0f
    var tabIndicatorTargetY: Float = 0f
    var tabIndicatorInitialized: Boolean = false
}
