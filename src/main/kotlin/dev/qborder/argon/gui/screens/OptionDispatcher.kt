package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.options.Collapsible
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionGroup
import net.minecraft.network.chat.Component

object OptionDispatcher {

    enum class RowKind { TopLevel, ExpandableChild, NestedChild }

    data class RowBounds(
        val x: Int,
        val y: Int,
        val w: Int,
        val clipTop: Int = Int.MIN_VALUE,
        val clipBottom: Int = Int.MAX_VALUE
    )

    interface Visitor {
        fun onHeader(name: Component, y: Int) {}
        fun onCollapsible(col: Collapsible, x: Int, y: Int, w: Int, summary: String? = null) {}
        fun onRow(option: Option<*>, bounds: RowBounds, kind: RowKind, isChildOfCollapsible: Boolean) {}
    }

    fun walk(
        groups: List<OptionGroup>,
        startY: Int,
        contentX: Int, contentW: Int,
        visitor: Visitor
    ) {
        OptionListWalker.walk(groups, startY, contentX, contentW, object : OptionListWalker.Visitor {
            override fun onGroupHeader(name: Component, y: Int) {
                visitor.onHeader(name, y)
            }
            override fun onCollapsible(col: Collapsible, x: Int, y: Int, w: Int, summary: String?) {
                visitor.onCollapsible(col, x, y, w, summary)
            }
            override fun onOption(
                option: Option<*>,
                x: Int,
                y: Int,
                w: Int,
                isChildOfCollapsible: Boolean,
                clipTop: Int,
                clipBottom: Int
            ) {
                visitor.onRow(option, RowBounds(x, y, w, clipTop, clipBottom), RowKind.TopLevel, isChildOfCollapsible)
            }
            override fun onExpandableChild(
                child: Option<*>,
                x: Int,
                y: Int,
                w: Int,
                clipTop: Int,
                clipBottom: Int
            ) {
                visitor.onRow(child, RowBounds(x, y, w, clipTop, clipBottom), RowKind.ExpandableChild, false)
            }
            override fun onNestedChild(
                child: Option<*>,
                x: Int,
                y: Int,
                w: Int,
                clipTop: Int,
                clipBottom: Int
            ) {
                visitor.onRow(child, RowBounds(x, y, w, clipTop, clipBottom), RowKind.NestedChild, false)
            }
        })
    }

    fun findBounds(
        groups: List<OptionGroup>,
        startY: Int,
        contentX: Int, contentW: Int,
        target: Option<*>
    ): RowBounds? {
        var found: RowBounds? = null
        walk(groups, startY, contentX, contentW, object : Visitor {
            override fun onRow(option: Option<*>, bounds: RowBounds, kind: RowKind, isChildOfCollapsible: Boolean) {
                if (found == null && option === target) found = bounds
            }
        })
        return found
    }
}
