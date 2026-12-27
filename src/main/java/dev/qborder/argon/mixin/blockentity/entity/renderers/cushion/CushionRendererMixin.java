//? if >=26.3 {
package dev.qborder.argon.mixin.blockentity.entity.renderers.cushion;

import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import dev.qborder.argon.blockentity.renderer.entity.ext.EntityRenderStateExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import net.minecraft.client.model.object.cushion.CushionModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.CushionRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.CushionRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.decoration.Cushion;

@Mixin(CushionRenderer.class)
public abstract class CushionRendererMixin extends EntityRenderer<Cushion, CushionRenderState> {

    @Shadow
    @Final
    private CushionModel model;

    protected CushionRendererMixin(EntityRendererProvider.Context context) {
        super(context);
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void argonBe$submit(final CushionRenderState state, final PoseStack poseStack, final SubmitNodeCollector submitNodeCollector, final CameraRenderState camera, CallbackInfo ci) {
        if(((EntityRenderStateExt)state).argonBe$isBaked()){
            super.submit(state, poseStack, submitNodeCollector, camera);
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    public void argonBe$cancelExtract(CallbackInfo ci, @Local CushionRenderState state, @Local Cushion entity){
        ((EntityRenderStateExt)state).argonBe$isBaked(RenderModeManager.isBaked((EntityExt)entity));
    }
}

//?}
