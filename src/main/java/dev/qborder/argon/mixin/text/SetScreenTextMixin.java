package dev.qborder.argon.mixin.text;

import dev.qborder.argon.text.TextEngine;
import dev.qborder.argon.text.TextLayoutCache;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class SetScreenTextMixin {
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void argonText$newEpoch(CallbackInfo ci) {
        TextEngine.epoch++;
        TextLayoutCache.clear();
    }
}
