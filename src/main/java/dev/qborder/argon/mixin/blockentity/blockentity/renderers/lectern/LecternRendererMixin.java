package dev.qborder.argon.mixin.blockentity.blockentity.renderers.lectern;

import net.minecraft.client.renderer.blockentity.LecternRenderer;
import net.minecraft.client.renderer.blockentity.state.LecternRenderState;
import net.minecraft.world.level.block.entity.LecternBlockEntity;

import com.llamalad7.mixinextras.sugar.Local;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityRenderStateExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LecternRenderer.class)
public abstract class LecternRendererMixin {
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    public void argonBe$cancelSubmit(CallbackInfo ci, @Local LecternRenderState state){
        if(((BlockEntityRenderStateExt)state).argonBe$isBaked()) ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    public void argonBe$cancelExtract(CallbackInfo ci, @Local LecternRenderState state, @Local LecternBlockEntity be){
        boolean isBaked = RenderModeManager.isBaked(be);
        ((BlockEntityRenderStateExt)state).argonBe$isBaked(isBaked);
        if(isBaked) ci.cancel();
    }
}
