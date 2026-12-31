package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.options.OptionPage
import dev.qborder.argon.gui.options.SupportStatus
import dev.qborder.argon.util.FuzzyMatcher

object OptionSearch {

    fun filter(pages: List<OptionPage>, query: String): List<OptionGroup> {
        val results = mutableListOf<OptionGroup>()
        for (page in pages) {
            for (group in page.groups) {
                val matching = group.options.filter { matches(it, query) }

                if (matching.isNotEmpty()) {
                    val resultGroup = OptionGroup(group.name, matching, group.collapsible, group.columns)
                    resultGroup.collapsible?.expanded = true
                    for (opt in matching) {
                        if (opt.supportStatus.isSupported) {
                            opt.expandable?.state?.setExpanded(true)
                        }
                    }
                    results.add(resultGroup)
                } else if (group.name != null && matchesFuzzy(group.name.string, query)) {
                    group.collapsible?.expanded = true
                    results.add(group)
                }
            }

            if (matchesFuzzy(page.name.string, query)) {
                for (group in page.groups) {
                    if (results.contains(group)) continue
                    val groupNameMatches = group.name?.let { matchesFuzzy(it.string, query) } == true
                    val hasMatchingOption = group.options.any { matches(it, query) }
                    if (groupNameMatches || hasMatchingOption) {
                        group.collapsible?.expanded = true
                        results.add(group)
                    }
                }
            }
        }
        return results
    }

    fun resetStates(pages: List<OptionPage>) {
        for (page in pages) {
            for (group in page.groups) {
                group.collapsible?.reset()
            }
            for (option in page.getAllOptions()) {
                option.expandable?.state?.reset()
            }
        }
        CollapseMemory.restorePages(pages)
    }

    private fun matches(option: Option<*>, query: String): Boolean {
        if (matchesSelf(option, query)) return true
        val exp = option.expandable ?: return false
        return exp.children.any { child -> matches(child, query) }
    }

    private fun matchesSelf(option: Option<*>, query: String): Boolean {
        if (matchesFuzzy(option.name.string, query)) return true
        if (option.id?.let { matchesFuzzy(it, query) } == true) return true
        if (option.summary?.string?.let { matchesFuzzy(it, query) } == true) return true
        if (option.tooltip?.string?.let { matchesFuzzy(it, query) } == true) return true
        if (option.conflictsWith.any { matchesFuzzy(it.modId, query) || matchesFuzzy(it.modName, query) }) return true
        if (option.turnsOffWith.any { matchesFuzzy(it.modId, query) || matchesFuzzy(it.modName, query) }) return true
        val statusMod = when (val status = option.supportStatus) {
            is SupportStatus.HandledByMod -> status.modName
            is SupportStatus.ConflictsWithMod -> status.modName
            is SupportStatus.TurnsOffWithMod -> status.modName
            is SupportStatus.RequiresMod -> status.modName
            else -> null
        }
        return statusMod != null && matchesFuzzy(statusMod, query)
    }

    private fun matchesFuzzy(text: String, query: String): Boolean {
        return FuzzyMatcher.matches(text, query)
    }
}
