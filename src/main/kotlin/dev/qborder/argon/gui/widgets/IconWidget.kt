package dev.qborder.argon.gui.widgets

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.resources.Identifier

class IconWidget(
    var x: Int,
    var y: Int,
    var size: Int,
    val texture: Identifier,
    private val onClick: () -> Unit
) {
    private val hover = HoverState()

    fun render(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        hover.update(mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size)
        UIRenderer.drawTintedTexture(context, texture, x, y, size, size, Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, hover.multiplier()))
    }

    fun mouseClick(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (button != 0) return false
        val mx = mouseX.toInt()
        val my = mouseY.toInt()
        if (mx >= x && mx < x + size && my >= y && my < y + size) {
            SoundUtil.playClick()
            onClick()
            return true
        }
        return false
    }
}
