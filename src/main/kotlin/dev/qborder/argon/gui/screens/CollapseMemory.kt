package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.options.Collapsible
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.options.OptionPage

object CollapseMemory {

    private val states = HashMap<String, Boolean>()

    fun save(key: String, expanded: Boolean) {
        states[key] = expanded
    }

    fun get(key: String): Boolean? = states[key]

    fun restorePages(pages: List<OptionPage>) {
        for (page in pages) {
            for (group in page.groups) {
                restoreCollapsible(group)
                for (option in group.options) {
                    restoreExpandable(option)
                }
            }
        }
    }

    fun saveCollapsible(col: Collapsible) {
        save(collapsibleKey(col), col.expanded)
    }

    fun saveExpandable(option: Option<*>) {
        val exp = option.expandable ?: return
        save(expandableKey(option), exp.state.expanded)
    }

    private fun restoreCollapsible(group: OptionGroup) {
        val col = group.collapsible ?: return
        val key = collapsibleKey(col)
        val saved = states[key] ?: return
        col.expanded = saved
        if (saved) {
            col.state.forceProgress(1f)
        } else {
            col.state.forceProgress(0f)
        }
    }

    private fun restoreExpandable(option: Option<*>) {
        val exp = option.expandable ?: return
        if (!option.supportStatus.isSupported) {
            exp.state.setExpanded(false)
            exp.state.forceProgress(0f)
            return
        }
        val key = expandableKey(option)
        val saved = states[key]
        if (saved != null) {
            exp.state.setExpanded(saved)
            if (saved) {
                exp.state.forceProgress(1f)
            } else {
                exp.state.forceProgress(0f)
            }
        }
        for (child in exp.children) {
            restoreExpandable(child)
        }
    }

    private fun collapsibleKey(col: Collapsible): String = "collapsible:${col.id}"

    private fun expandableKey(option: Option<*>): String =
        "expandable:${option.id ?: option.name.string}"
}
