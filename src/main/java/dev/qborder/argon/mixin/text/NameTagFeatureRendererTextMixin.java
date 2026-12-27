package dev.qborder.argon.mixin.text;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.text.TextRenderCache;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.minecraft.client.renderer.feature.NameTagFeatureRenderer")
public abstract class NameTagFeatureRendererTextMixin {
    //? if =26.2 {
    /*@WrapOperation(method = "buildGroup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font$PreparedText;visit(Lnet/minecraft/client/gui/Font$GlyphVisitor;)V"))
    private void argonText$stringQuads(Font.PreparedText prepared, Font.GlyphVisitor visitor, Operation<Void> original) {
        TextRenderCache.visitWorld(prepared, visitor, original);
    }
    *///?}
}
