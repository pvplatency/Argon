package dev.qborder.argon.gui.options

import net.minecraft.network.chat.Component

class Collapsible(
    val id: String,
    val label: Component,
    defaultExpanded: Boolean = false
) {
    val state = ExpandState(defaultExpanded)

    var expanded: Boolean
        get() = state.expanded
        set(value) { state.setExpanded(value) }

    fun toggle() = state.toggle()
    fun reset() = state.reset()
    fun childrenHeight(count: Int, optionH: Int, gap: Int): Int =
        state.childrenHeight(count, optionH, gap)
}
