package dev.qborder.argon.util

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen

object ScreenUtil {
    @JvmStatic
    fun open(screen: Screen?) {
        Minecraft.getInstance().gui.setScreen(screen)
    }
}
