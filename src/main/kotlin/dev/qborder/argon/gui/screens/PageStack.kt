package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.options.OptionPage

class PageStack {

    private val stack = ArrayDeque<PageView>()

    fun push(view: PageView) {
        stack.addLast(view)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        stack.removeLast()
        return true
    }

    fun current(): PageView = stack.last()

    fun depth(): Int = stack.size

    fun canGoBack(): Boolean = stack.size > 1

    fun allPages(): List<OptionPage> = stack.flatMap { it.pages }

    fun clear() {
        stack.clear()
    }
}
