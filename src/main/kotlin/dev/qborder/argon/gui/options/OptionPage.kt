package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.render.Icon
import dev.qborder.argon.gui.widgets.Badge
import net.minecraft.network.chat.Component

class OptionPage(
    val name: Component,
    val groups: List<OptionGroup>,
    val badge: Badge? = null,
    val icon: Icon? = null
) {
    fun getAllOptions(): List<Option<*>> = groups.flatMap { group ->
        group.options.flatMap { opt ->
            val list = mutableListOf<Option<*>>(opt)
            opt.expandable?.children?.forEach { child ->
                list.add(child)
                child.expandable?.children?.let { list.addAll(it) }
            }
            list
        }
    }

    fun hasChanges(): Boolean = getAllOptions().any { it.hasChanged }

    fun changedFlags(): Set<OptionFlag> = getAllOptions()
        .filter { it.hasChanged }
        .flatMapTo(mutableSetOf()) { it.flags }

    fun applyAll() = getAllOptions().forEach { it.apply() }
    fun resetAll() = getAllOptions().forEach { it.reset() }

    class Builder {
        private var name: Component = Component.empty()
        private val groups = mutableListOf<OptionGroup>()
        private var badge: Badge? = null
        private var icon: Icon? = null

        fun name(name: Component) = apply { this.name = name }
        fun group(group: OptionGroup) = apply { groups.add(group) }
        fun groups(vararg groups: OptionGroup) = apply { this.groups.addAll(groups) }
        fun badge(badge: Badge?) = apply { this.badge = badge }
        fun icon(icon: Icon?) = apply { this.icon = icon }

        fun build(): OptionPage = OptionPage(name, groups.toList(), badge, icon)
    }

    companion object {
        fun builder(): Builder = Builder()
    }
}
