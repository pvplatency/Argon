package dev.qborder.argon.gui.render

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font

object TextUtil {
    fun wrap(text: String, maxWidth: Int, font: Font): List<String> {
        val result = mutableListOf<String>()
        for (paragraph in text.split("\n")) {
            if (paragraph.isEmpty()) {
                result.add("")
                continue
            }
            if (font.width(paragraph) <= maxWidth) {
                result.add(paragraph)
                continue
            }
            val current = StringBuilder()
            for (word in paragraph.split(" ")) {
                val test = if (current.isEmpty()) word else "$current $word"
                if (font.width(test) > maxWidth && current.isNotEmpty()) {
                    result.add(current.toString())
                    current.clear()
                    current.append(word)
                } else {
                    if (current.isNotEmpty()) current.append(" ")
                    current.append(word)
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return result
    }

    fun wrap(text: String, maxWidth: Int): List<String> =
        wrap(text, maxWidth, Minecraft.getInstance().font)
}
