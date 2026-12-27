package dev.qborder.argon.gui.options

import net.minecraft.network.chat.Component

class OptionGroup(
    val name: Component?,
    val options: List<Option<*>>,
    val collapsible: Collapsible? = null,
    val columns: Int = 1
) {
    class Builder {
        private var name: Component? = null
        private val options = mutableListOf<Option<*>>()
        private var collapsible: Collapsible? = null
        private var columns: Int = 1

        fun name(name: Component?) = apply { this.name = name }
        fun option(option: Option<*>) = apply { options.add(option) }
        fun options(vararg options: Option<*>) = apply { this.options.addAll(options) }
        fun collapsible(id: String, label: Component, defaultExpanded: Boolean = false) = apply {
            this.collapsible = Collapsible(id, label, defaultExpanded)
        }
        fun columns(columns: Int) = apply { this.columns = columns.coerceIn(1, 2) }

        fun build(): OptionGroup = OptionGroup(name, options.toList(), collapsible, columns)
    }

    companion object {
        fun builder(): Builder = Builder()
    }
}
