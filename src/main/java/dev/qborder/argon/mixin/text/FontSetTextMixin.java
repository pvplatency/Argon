package dev.qborder.argon.mixin.text;

import dev.qborder.argon.text.GlyphCache;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontSet.class)
public abstract class FontSetTextMixin {
    @Inject(method = "resetTextures", at = @At("HEAD"))
    private void argonText$atlasCleared(CallbackInfo ci) {
        GlyphCache.clearQuadPages();
    }
}
