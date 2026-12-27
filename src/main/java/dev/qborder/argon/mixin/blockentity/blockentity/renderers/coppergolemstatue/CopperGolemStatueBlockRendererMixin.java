package dev.qborder.argon.mixin.blockentity.blockentity.renderers.coppergolemstatue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;

import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityRenderStateExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import net.minecraft.client.renderer.blockentity.CopperGolemStatueBlockRenderer;
import net.minecraft.client.renderer.blockentity.state.CopperGolemStatueRenderState;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;

@Mixin(CopperGolemStatueBlockRenderer.class)
public abstract class CopperGolemStatueBlockRendererMixin {
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    public void argonBe$cancelSubmit(CallbackInfo ci, @Local CopperGolemStatueRenderState state){
        if(((BlockEntityRenderStateExt)state).argonBe$isBaked()) ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    public void argonBe$cancelExtract(CallbackInfo ci, @Local CopperGolemStatueRenderState state, @Local CopperGolemStatueBlockEntity be){
        boolean isBaked = RenderModeManager.isBaked(be);
        ((BlockEntityRenderStateExt)state).argonBe$isBaked(isBaked);
        if(isBaked) ci.cancel();
    }
}
