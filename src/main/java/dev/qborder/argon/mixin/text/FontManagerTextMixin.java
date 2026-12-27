package dev.qborder.argon.mixin.text;

import dev.qborder.argon.text.TextEngine;
import dev.qborder.argon.text.TextLayoutCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontManager.class)
public abstract class FontManagerTextMixin {
    @Inject(method = {"apply", "updateOptions"}, at = @At("TAIL"))
    private void argonText$forgetPrepared(CallbackInfo ci) {
        TextLayoutCache.clear();
    }

    @Inject(method = "apply", at = @At("HEAD"))
    private void argonText$checkTextShaders(CallbackInfo ci) {
        TextEngine.checkTextShaders(Minecraft.getInstance().getResourceManager());
    }
}
