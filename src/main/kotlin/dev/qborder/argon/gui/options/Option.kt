package dev.qborder.argon.gui.options

import dev.qborder.argon.cfg.ApplyEffect
import dev.qborder.argon.cfg.OptionImpact
import dev.qborder.argon.gui.widgets.Badge
import net.minecraft.network.chat.Component
import java.util.function.Consumer
import java.util.function.Supplier

class Option<T>(
    val name: Component,
    val tooltip: Component?,
    val control: Control<T>,
    val binding: OptionBinding<T>,
    val flags: Set<OptionFlag> = emptySet(),
    val enabled: Supplier<Boolean> = Supplier { true },
    val impact: OptionImpact? = null,
    val applyEffect: ApplyEffect? = null,
    val supportStatus: SupportStatus = SupportStatus.Supported,
    val expandable: ExpandableOption? = null,
    val badge: Badge? = null,
    val id: String? = null,
    val conflictsWith: List<ModRule> = emptyList(),
    val turnsOffWith: List<ModRule> = emptyList(),
    val defaultValue: T? = null,
    val isSubSection: Boolean = false,
    val summary: Component? = null
) {
    private var originalVal: T = binding.get()
    private var pendingVal: T = originalVal

    val value: T get() = pendingVal
    val originalValue: T get() = originalVal
    val hasChanged: Boolean get() = pendingVal != originalVal
    val isEnabled: Boolean get() = enabled.get()
    val isModifiedFromDefault: Boolean get() = defaultValue != null && pendingVal != defaultValue

    fun setValue(newValue: T) {
        pendingVal = newValue
    }

    fun resetToDefault() {
        val def = defaultValue ?: return
        pendingVal = def
        control.syncValue(def)
    }

    fun apply() {
        binding.set(pendingVal)
        originalVal = pendingVal
    }

    fun reset() {
        pendingVal = originalVal
    }

    fun refresh() {
        originalVal = binding.get()
        pendingVal = originalVal
    }

    class Builder<T> {
        private var name: Component = Component.empty()
        private var tooltip: Component? = null
        private var control: Control<T>? = null
        private var binding: OptionBinding<T>? = null
        private val flags: MutableSet<OptionFlag> = mutableSetOf()
        private var enabled: Supplier<Boolean> = Supplier { true }
        private var impact: OptionImpact? = null
        private var applyEffect: ApplyEffect? = null
        private var supportStatus: SupportStatus = SupportStatus.Supported
        private var children: List<Option<*>> = emptyList()
        private var defaultExpanded: Boolean = false
        private var childColumns: Int = 1
        private var badge: Badge? = null
        private var id: String? = null
        private val conflictsWith: MutableList<ModRule> = mutableListOf()
        private val turnsOffWith: MutableList<ModRule> = mutableListOf()
        private var defaultValue: T? = null
        private var isSubSection: Boolean = false
        private var summary: Component? = null

        fun name(name: Component) = apply { this.name = name }
        fun tooltip(tooltip: Component?) = apply { this.tooltip = tooltip }
        fun summary(summary: Component?) = apply { this.summary = summary }
        fun control(control: Control<T>) = apply { this.control = control }
        fun binding(binding: OptionBinding<T>) = apply { this.binding = binding }
        fun binding(getter: Supplier<T>, setter: Consumer<T>) = apply {
            this.binding = OptionBinding.of(getter, setter)
        }
        fun flag(flag: OptionFlag) = apply { this.flags.add(flag) }
        fun flags(vararg flags: OptionFlag) = apply { this.flags.addAll(flags) }
        fun enabled(enabled: Supplier<Boolean>) = apply { this.enabled = enabled }
        fun impact(impact: OptionImpact) = apply { this.impact = impact }
        fun applyEffect(effect: ApplyEffect) = apply { this.applyEffect = effect }
        fun supportStatus(status: SupportStatus) = apply { this.supportStatus = status }
        fun children(vararg opts: Option<*>, defaultExpanded: Boolean = false, columns: Int = 1) = apply {
            this.children = opts.toList()
            this.defaultExpanded = defaultExpanded
            this.childColumns = columns.coerceIn(1, 2)
        }
        fun defaultValue(value: T) = apply { this.defaultValue = value }
        fun subSection(value: Boolean = true) = apply { this.isSubSection = value }
        fun badge(badge: Badge?) = apply { this.badge = badge }
        fun id(id: String) = apply { this.id = id }
        fun conflictsWith(modId: String, modName: String) = apply {
            this.conflictsWith.add(ModRule(modId, modName))
        }
        fun turnsOffWith(modId: String, modName: String) = apply {
            this.turnsOffWith.add(ModRule(modId, modName))
        }

        fun build(): Option<T> {
            val ctrl = requireNotNull(control) { "Control must be set" }
            val bind = requireNotNull(binding) { "Binding must be set" }
            val conflictList = conflictsWith.toList()
            val turnOffList = turnsOffWith.toList()
            val resolvedStatus = resolveStatus(supportStatus, conflictList, turnOffList)
            val resolvedChildren = children.map { child ->
                inheritModRules(child, conflictList, turnOffList)
            }
            val expanded = defaultExpanded && resolvedStatus.isSupported
            val expandable = if (resolvedChildren.isNotEmpty()) ExpandableOption(resolvedChildren, ExpandState(expanded), childColumns) else null
            return Option(name, tooltip, ctrl, bind, flags, enabled, impact, applyEffect, resolvedStatus, expandable, badge, id, conflictList, turnOffList, defaultValue, isSubSection, summary)
        }

        private fun resolveStatus(
            base: SupportStatus,
            conflicts: List<ModRule>,
            turnsOff: List<ModRule>
        ): SupportStatus {
            if (!base.isSupported) return base
            conflicts.firstOrNull { it.isLoaded }?.let { return SupportStatus.ConflictsWithMod(it.modName) }
            turnsOff.firstOrNull { it.isLoaded }?.let { return SupportStatus.TurnsOffWithMod(it.modName) }
            return base
        }

        private fun <C> inheritModRules(
            child: Option<C>,
            parentConflicts: List<ModRule>,
            parentTurnsOff: List<ModRule>
        ): Option<C> {
            val mergedConflicts = if (child.conflictsWith.isNotEmpty() || parentConflicts.isEmpty()) child.conflictsWith else parentConflicts
            val mergedTurnsOff = if (child.turnsOffWith.isNotEmpty() || parentTurnsOff.isEmpty()) child.turnsOffWith else parentTurnsOff
            if (mergedConflicts === child.conflictsWith && mergedTurnsOff === child.turnsOffWith) {
                return child
            }
            val mergedStatus = resolveStatus(child.supportStatus, mergedConflicts, mergedTurnsOff)
            val childExpandable = child.expandable?.let { exp ->
                val nested = exp.children.map { inheritModRules(it, mergedConflicts, mergedTurnsOff) }
                ExpandableOption(nested, ExpandState(exp.state.expanded && mergedStatus.isSupported), exp.columns)
            }
            return Option(
                child.name,
                child.tooltip,
                child.control,
                child.binding,
                child.flags,
                child.enabled,
                child.impact,
                child.applyEffect,
                mergedStatus,
                childExpandable,
                child.badge,
                child.id,
                mergedConflicts,
                mergedTurnsOff,
                child.defaultValue,
                child.isSubSection,
                child.summary
            )
        }
    }

    companion object {
        fun <T> builder(): Builder<T> = Builder()

        fun subSection(
            id: String,
            name: Component,
            vararg children: Option<*>,
            defaultExpanded: Boolean = false,
            columns: Int = 1
        ): Option<String> {
            return builder<String>()
                .id(id)
                .name(name)
                .control(InfoControl.of(""))
                .binding({ "" }, { })
                .subSection(true)
                .children(*children, defaultExpanded = defaultExpanded, columns = columns)
                .build()
        }
    }
}
