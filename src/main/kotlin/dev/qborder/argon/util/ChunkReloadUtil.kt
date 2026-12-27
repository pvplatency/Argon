package dev.qborder.argon.util

import net.minecraft.client.Minecraft

object ChunkReloadUtil {
    fun reloadVisible() {
        Minecraft.getInstance().levelExtractor.allChanged()
    }
}
