package dev.qborder.argon.mixin.blockentity.blockentity.renderers.sign;

import org.joml.Math;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import dev.qborder.argon.blockentity.compat.ModCompat;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;

import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;

@Mixin(AbstractSignRenderer.class)
public abstract class AbstractSignRendererMixin {
    @Inject(method = "submitSignText", at = @At("HEAD"), cancellable = true)
    public void argonBe$cancelSignText(CallbackInfo ci, @Local(argsOnly = true) PoseStack poseStack){
        if(BlockEntityConfig.SIGN_TEXT_CULLING.getValue() && (ModCompat.isShadowPass() || !argonBe$isFacingCamera(poseStack))) ci.cancel();
    }

    @Unique
    private static boolean argonBe$isFacingCamera(PoseStack poseStack) {
        PoseStack.Pose topPose = poseStack.last();
        Matrix4f pose = topPose.pose();
        Matrix3f normal = topPose.normal();
        return Math.fma(normal.m20(), pose.m30(), Math.fma(normal.m21(), pose.m31(), normal.m22() * pose.m32())) < 0.0f;
    }
}
