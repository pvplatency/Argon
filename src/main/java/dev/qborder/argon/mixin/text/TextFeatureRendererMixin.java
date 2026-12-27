package dev.qborder.argon.mixin.text;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.text.TextRenderCache;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TextFeatureRenderer.class)
public abstract class TextFeatureRendererMixin {
    //? if >=26.3 {
    @WrapOperation(method = "renderText", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font$PreparedText;visit(Lnet/minecraft/client/gui/Font$GlyphVisitor;)V"))
    private static void argonText$stringQuads(Font.PreparedText prepared, Font.GlyphVisitor visitor, Operation<Void> original) {
        TextRenderCache.visitWorld(prepared, visitor, original);
    }
    //?} else {
    /*@WrapOperation(method = "buildGroup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font$PreparedText;visit(Lnet/minecraft/client/gui/Font$GlyphVisitor;)V"))
    private void argonText$stringQuads(Font.PreparedText prepared, Font.GlyphVisitor visitor, Operation<Void> original) {
        TextRenderCache.visitWorld(prepared, visitor, original);
    }
    *///?}
}
