package dev.qborder.argon.mixin.text;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.qborder.argon.text.TextEngine;
import dev.qborder.argon.text.TextRenderCache;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererTextMixin {
    @Shadow
    @Final
    private GuiRenderState renderState;

    @Inject(method = "render", at = @At("HEAD"))
    private void argonText$nextFrame(CallbackInfo ci) {
        TextEngine.nextFrame();
    }

    @WrapMethod(method = "prepareText")
    private void argonText$submitRuns(Operation<Void> original) {
        if (TextEngine.enabled) {
            this.renderState.forEachText(text -> TextRenderCache.submit(this.renderState, text));
        } else {
            original.call();
        }
    }
}
