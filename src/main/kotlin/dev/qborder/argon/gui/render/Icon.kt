package dev.qborder.argon.gui.render

import net.minecraft.resources.Identifier

sealed class Icon {
    abstract val defaultColor: Int

    class Glyph(
        val char: String,
        override val defaultColor: Int = Colors.FOREGROUND_DIM
    ) : Icon()

    class Texture(
        val location: Identifier,
        override val defaultColor: Int = Colors.FOREGROUND_DIM
    ) : Icon()
}
