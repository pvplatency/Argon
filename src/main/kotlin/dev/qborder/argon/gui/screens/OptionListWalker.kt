package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.options.Collapsible
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionGroup
import dev.qborder.argon.gui.screens.OptionRenderer.GROUP_HEADER_HEIGHT
import dev.qborder.argon.gui.screens.OptionRenderer.GROUP_SPACING
import dev.qborder.argon.gui.screens.OptionRenderer.INDENT
import dev.qborder.argon.gui.screens.OptionRenderer.optionHeight as rowHeight
import net.minecraft.network.chat.Component
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object OptionListWalker {

    private const val GRID_GAP = 4

    interface Visitor {
        fun onGroupHeader(name: Component, y: Int) {}
        fun onCollapsible(col: Collapsible, x: Int, y: Int, w: Int, summary: String? = null) {}
        fun onOption(
            option: Option<*>,
            x: Int,
            y: Int,
            w: Int,
            isChildOfCollapsible: Boolean,
            clipTop: Int = Int.MIN_VALUE,
            clipBottom: Int = Int.MAX_VALUE
        ) {}
        fun onExpandableChild(
            child: Option<*>,
            x: Int,
            y: Int,
            w: Int,
            clipTop: Int = Int.MIN_VALUE,
            clipBottom: Int = Int.MAX_VALUE
        ) {}
        fun onNestedChild(
            child: Option<*>,
            x: Int,
            y: Int,
            w: Int,
            clipTop: Int = Int.MIN_VALUE,
            clipBottom: Int = Int.MAX_VALUE
        ) {}
    }

    private fun countSummary(group: OptionGroup): String? {
        val boolOpts = group.options.filter { it.value is Boolean }
        if (boolOpts.isEmpty()) return null
        val on = boolOpts.count { it.value == true }
        return Component.translatable("argon.group.count_summary", on, boolOpts.size).string
    }

    fun walk(
        groups: List<OptionGroup>,
        startY: Int,
        contentX: Int, contentW: Int,
        visitor: Visitor
    ) {
        var yOffset = startY

        for (group in groups) {
            if (group.name != null) {
                visitor.onGroupHeader(group.name, yOffset)
                yOffset += GROUP_HEADER_HEIGHT
            }

            val rowH = rowHeight()
            val col = group.collapsible
            var colClipTop = Int.MIN_VALUE
            var colClipBottom = Int.MAX_VALUE
            var colAnimLimit = Int.MAX_VALUE
            if (col != null) {
                visitor.onCollapsible(col, contentX + 4, yOffset, contentW - 8, countSummary(group))
                yOffset += rowH + 2
                colAnimLimit = (collapsibleFullHeight(group, rowH) * col.state.animationProgress).roundToInt()
                if (colAnimLimit <= 0) {
                    yOffset += GROUP_SPACING
                    continue
                }
                colClipTop = yOffset
                colClipBottom = yOffset + colAnimLimit
            }

            val indent = if (col != null) INDENT else 0
            val colStartY = yOffset

            if (group.columns == 2) {
                val innerX = contentX + 4 + indent
                val innerW = contentW - 8 - indent
                val cellW = (innerW - GRID_GAP) / 2
                var i = 0
                while (i < group.options.size) {
                    if (yOffset >= colClipBottom) break
                    visitor.onOption(group.options[i], innerX, yOffset, cellW, col != null, colClipTop, colClipBottom)
                    if (i + 1 < group.options.size) {
                        visitor.onOption(group.options[i + 1], innerX + cellW + GRID_GAP, yOffset, innerW - cellW - GRID_GAP, col != null, colClipTop, colClipBottom)
                    }
                    yOffset += rowH + 2
                    i += 2
                }
            } else {
                for (option in group.options) {
                    if (yOffset >= colClipBottom) break
                    val optH = rowHeightFor(option, rowH)
                    visitor.onOption(option, contentX + 4 + indent, yOffset, contentW - 8 - indent, col != null, colClipTop, colClipBottom)
                    yOffset += optH + 2

                    val exp = option.expandable
                    if (exp != null && exp.state.animationProgress > 0.001f) {
                        val childTotalH = childrenBlockHeight(exp.children, exp.columns, rowH)
                        val animH = (childTotalH * exp.state.animationProgress).roundToInt()
                        if (animH > 0) {
                            val childStartY = yOffset
                            val childClipTop = max(colClipTop, childStartY)
                            val childClipBottom = min(colClipBottom, childStartY + animH)
                            val childBaseX = contentX + 4 + INDENT + indent
                            val childBaseW = contentW - 8 - INDENT - indent
                            if (exp.columns == 2) {
                                val cellW = (childBaseW - GRID_GAP) / 2
                                var i = 0
                                while (i < exp.children.size) {
                                    if (yOffset >= childClipBottom) break
                                    val first = exp.children[i]
                                    if (isFullWidthChild(first)) {
                                        val firstH = rowHeightFor(first, rowH)
                                        visitor.onExpandableChild(first, childBaseX, yOffset, childBaseW, childClipTop, childClipBottom)
                                        yOffset += firstH + 2
                                        val nested = first.expandable
                                        if (nested != null && nested.state.animationProgress > 0.001f) {
                                            val nestedTotalH = childrenBlockHeight(nested.children, nested.columns, rowH)
                                            val nestedAnimH = (nestedTotalH * nested.state.animationProgress).roundToInt()
                                            if (nestedAnimH > 0) {
                                                val nestedStartY = yOffset
                                                val nestedClipTop = max(childClipTop, nestedStartY)
                                                val nestedClipBottom = min(childClipBottom, nestedStartY + nestedAnimH)
                                                walkNestedChildren(nested.children, nested.columns, childBaseX + INDENT, childBaseW - INDENT, yOffset, rowH, nestedClipTop, nestedClipBottom, visitor)
                                                yOffset = nestedStartY + nestedAnimH
                                            }
                                        }
                                        i += 1
                                    } else {
                                        val second = if (i + 1 < exp.children.size) exp.children[i + 1] else null
                                        if (second != null && !isFullWidthChild(second)) {
                                            visitor.onExpandableChild(first, childBaseX, yOffset, cellW, childClipTop, childClipBottom)
                                            visitor.onExpandableChild(second, childBaseX + cellW + GRID_GAP, yOffset, childBaseW - cellW - GRID_GAP, childClipTop, childClipBottom)
                                            i += 2
                                        } else {
                                            visitor.onExpandableChild(first, childBaseX, yOffset, childBaseW, childClipTop, childClipBottom)
                                            i += 1
                                        }
                                        yOffset += rowH + 2
                                    }
                                }
                            } else {
                                for (child in exp.children) {
                                    if (yOffset >= childClipBottom) break
                                    val childH = rowHeightFor(child, rowH)
                                    visitor.onExpandableChild(child, childBaseX, yOffset, childBaseW, childClipTop, childClipBottom)
                                    yOffset += childH + 2

                                    val nested = child.expandable
                                    if (nested != null && nested.state.animationProgress > 0.001f) {
                                        val nestedTotalH = childrenBlockHeight(nested.children, nested.columns, rowH)
                                        val nestedAnimH = (nestedTotalH * nested.state.animationProgress).roundToInt()
                                        if (nestedAnimH > 0) {
                                            val nestedStartY = yOffset
                                            val nestedClipTop = max(childClipTop, nestedStartY)
                                            val nestedClipBottom = min(childClipBottom, nestedStartY + nestedAnimH)
                                            walkNestedChildren(nested.children, nested.columns, childBaseX + INDENT, childBaseW - INDENT, yOffset, rowH, nestedClipTop, nestedClipBottom, visitor)
                                            yOffset = nestedStartY + nestedAnimH
                                        }
                                    }
                                }
                            }
                            yOffset = childStartY + animH
                        }
                    }
                }
            }
            if (col != null) {
                yOffset = colStartY + colAnimLimit
            }
            yOffset += GROUP_SPACING
        }
    }

    private fun rowHeightFor(option: Option<*>, defaultH: Int): Int =
        if (option.isSubSection) OptionRenderer.SUB_SECTION_HEIGHT else defaultH

    private fun isFullWidthChild(option: Option<*>): Boolean =
        option.isSubSection || option.control is dev.qborder.argon.gui.options.SliderControl || option.control is dev.qborder.argon.gui.options.SegmentedControl || option.expandable != null

    private fun walkNestedChildren(
        children: List<Option<*>>,
        columns: Int,
        baseX: Int,
        baseW: Int,
        startY: Int,
        rowH: Int,
        clipTop: Int,
        clipBottom: Int,
        visitor: Visitor
    ): Int {
        var yOffset = startY
        if (columns == 2) {
            val cellW = (baseW - GRID_GAP) / 2
            var i = 0
            while (i < children.size) {
                if (yOffset >= clipBottom) break
                val first = children[i]
                if (isFullWidthChild(first)) {
                    visitor.onNestedChild(first, baseX, yOffset, baseW, clipTop, clipBottom)
                    yOffset += rowHeightFor(first, rowH) + 2
                    val nested = first.expandable
                    if (nested != null && nested.state.animationProgress > 0.001f) {
                        val nestedTotalH = childrenBlockHeight(nested.children, nested.columns, rowH)
                        val nestedAnimH = (nestedTotalH * nested.state.animationProgress).roundToInt()
                        if (nestedAnimH > 0) {
                            val nestedStartY = yOffset
                            val nestedClipTop = max(clipTop, nestedStartY)
                            val nestedClipBottom = min(clipBottom, nestedStartY + nestedAnimH)
                            walkNestedChildren(nested.children, nested.columns, baseX + INDENT, baseW - INDENT, yOffset, rowH, nestedClipTop, nestedClipBottom, visitor)
                            yOffset = nestedStartY + nestedAnimH
                        }
                    }
                    i += 1
                } else {
                    val second = if (i + 1 < children.size) children[i + 1] else null
                    if (second != null && !isFullWidthChild(second)) {
                        visitor.onNestedChild(first, baseX, yOffset, cellW, clipTop, clipBottom)
                        visitor.onNestedChild(second, baseX + cellW + GRID_GAP, yOffset, baseW - cellW - GRID_GAP, clipTop, clipBottom)
                        i += 2
                    } else {
                        visitor.onNestedChild(first, baseX, yOffset, baseW, clipTop, clipBottom)
                        i += 1
                    }
                    yOffset += rowH + 2
                }
            }
        } else {
            for (nestedChild in children) {
                if (yOffset >= clipBottom) break
                visitor.onNestedChild(nestedChild, baseX, yOffset, baseW, clipTop, clipBottom)
                yOffset += rowHeightFor(nestedChild, rowH) + 2
                val nested = nestedChild.expandable
                if (nested != null && nested.state.animationProgress > 0.001f) {
                    val nestedTotalH = childrenBlockHeight(nested.children, nested.columns, rowH)
                    val nestedAnimH = (nestedTotalH * nested.state.animationProgress).roundToInt()
                    if (nestedAnimH > 0) {
                        val nestedStartY = yOffset
                        val nestedClipTop = max(clipTop, nestedStartY)
                        val nestedClipBottom = min(clipBottom, nestedStartY + nestedAnimH)
                        walkNestedChildren(nested.children, nested.columns, baseX + INDENT, baseW - INDENT, yOffset, rowH, nestedClipTop, nestedClipBottom, visitor)
                        yOffset = nestedStartY + nestedAnimH
                    }
                }
            }
        }
        return yOffset
    }

    private fun collapsibleFullHeight(group: OptionGroup, rowH: Int): Int {
        if (group.columns == 2) {
            val rows = (group.options.size + 1) / 2
            return rows * (rowH + 2)
        }
        var total = 0
        for (option in group.options) {
            total += rowHeightFor(option, rowH) + 2
            val exp = option.expandable
            if (exp != null && exp.state.animationProgress > 0.001f) {
                val childH = childrenBlockHeight(exp.children, exp.columns, rowH)
                total += (childH * exp.state.animationProgress).roundToInt()
            }
        }
        return total
    }

    private fun childrenBlockHeight(children: List<Option<*>>, columns: Int, rowH: Int): Int {
        var total = 0
        if (columns == 2) {
            var i = 0
            while (i < children.size) {
                val first = children[i]
                if (isFullWidthChild(first)) {
                    total += rowHeightFor(first, rowH) + 2
                    val nested = first.expandable
                    if (nested != null && nested.state.animationProgress > 0.001f) {
                        val nestedH = childrenBlockHeight(nested.children, nested.columns, rowH)
                        total += (nestedH * nested.state.animationProgress).roundToInt()
                    }
                    i += 1
                } else {
                    val second = if (i + 1 < children.size) children[i + 1] else null
                    i += if (second != null && !isFullWidthChild(second)) 2 else 1
                    total += rowH + 2
                }
            }
        } else {
            for (child in children) {
                total += rowHeightFor(child, rowH) + 2
                val nested = child.expandable
                if (nested != null && nested.state.animationProgress > 0.001f) {
                    val nestedH = childrenBlockHeight(nested.children, nested.columns, rowH)
                    total += (nestedH * nested.state.animationProgress).roundToInt()
                }
            }
        }
        return total
    }

    fun optionHeight(option: Option<*>): Int {
        val rowH = rowHeight()
        val exp = option.expandable ?: return rowHeightFor(option, rowH) + 2
        val childH = childrenBlockHeight(exp.children, exp.columns, rowH)
        val animatedChildH = (childH * exp.state.animationProgress).roundToInt()
        return rowHeightFor(option, rowH) + 2 + animatedChildH
    }

    fun groupChildrenHeight(group: OptionGroup): Int {
        val rowH = rowHeight()
        val col = group.collapsible
        if (col != null) {
            val animH = (collapsibleFullHeight(group, rowH) * col.state.animationProgress).roundToInt()
            return rowH + 2 + animH
        }
        if (group.columns == 2) {
            val rows = (group.options.size + 1) / 2
            return rows * (rowH + 2)
        }
        return group.options.sumOf { optionHeight(it) }
    }

    fun calcMaxScroll(groups: List<OptionGroup>, contentH: Int): Float {
        var totalH = 0
        for (group in groups) {
            if (group.name != null) totalH += GROUP_HEADER_HEIGHT
            totalH += groupChildrenHeight(group)
            totalH += GROUP_SPACING
        }
        return kotlin.math.max(0f, (totalH - contentH).toFloat())
    }
}
