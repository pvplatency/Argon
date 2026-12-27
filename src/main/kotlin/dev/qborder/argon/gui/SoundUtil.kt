package dev.qborder.argon.gui

import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvents

object SoundUtil {
    private const val CLICK_VOLUME = 1.0f
    private const val CLICK_QUIET_VOLUME = 0.4f

    fun playClick() {
        //? if >=26.4 {
        Minecraft.getInstance().soundManager.play(
            SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, CLICK_VOLUME, CLICK_VOLUME)
        )
        //?} else {
        /*Minecraft.getInstance().soundManager.play(
            SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), CLICK_VOLUME, CLICK_VOLUME)
        )
        *///?}
    }

    fun playClickQuiet() {
        //? if >=26.4 {
        Minecraft.getInstance().soundManager.play(
            SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, CLICK_VOLUME, CLICK_QUIET_VOLUME)
        )
        //?} else {
        /*Minecraft.getInstance().soundManager.play(
            SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), CLICK_VOLUME, CLICK_QUIET_VOLUME)
        )
        *///?}
    }
}
