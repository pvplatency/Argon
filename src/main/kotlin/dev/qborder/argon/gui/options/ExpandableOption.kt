package dev.qborder.argon.gui.options

class ExpandableOption(
    val children: List<Option<*>>,
    val state: ExpandState = ExpandState(),
    val columns: Int = 1
)
