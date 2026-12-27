package dev.qborder.argon.gui.options

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

interface Control<T> {
    fun render(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, focused: Boolean)
    fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean
    fun mouseDrag(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, deltaX: Double, deltaY: Double): Boolean
    fun mouseRelease(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean
    fun keyPress(keyCode: Int, scanCode: Int, modifiers: Int): Boolean
    fun getDisplayValue(): Component
    fun formatValue(value: T): Component
    fun setValueChangeListener(listener: (T) -> Unit)
    fun syncValue(newValue: T)
    fun renderedWidth(): Int = 16
}

abstract class AbstractControl<T>(protected var value: T) : Control<T> {
    protected var changeListener: ((T) -> Unit)? = null

    override fun setValueChangeListener(listener: (T) -> Unit) {
        changeListener = listener
    }

    override fun syncValue(newValue: T) {
        value = newValue
    }

    protected fun notifyChange() {
        changeListener?.invoke(value)
    }

    override fun mouseDrag(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, deltaX: Double, deltaY: Double) = false
    override fun mouseRelease(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int) = false
    override fun keyPress(keyCode: Int, scanCode: Int, modifiers: Int) = false
}
