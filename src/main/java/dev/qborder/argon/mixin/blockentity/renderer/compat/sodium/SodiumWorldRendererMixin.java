package dev.qborder.argon.mixin.blockentity.renderer.compat.sodium;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Local;

import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.renderer.blockentity.SpecialBlockEntityRenderingManager;
import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.minecraft.world.entity.Entity;
//? if >=26.3 {
import net.minecraft.world.entity.decoration.Cushion;
//?}
import net.minecraft.world.level.block.entity.BlockEntity;

@Pseudo
@Mixin(value = SodiumWorldRenderer.class, remap = false)
public abstract class SodiumWorldRendererMixin {

    @Inject(method = "extractBlockEntity", at = @At("HEAD"), cancellable = true)
    public void argonBe$preventUselessExtraction(CallbackInfo ci, @Local(argsOnly = true) BlockEntity be){
        if(SpecialBlockEntityRenderingManager.shouldSkipRendering(be)){
            ci.cancel();
        }
    }

    @Inject(
        method = "isEntityVisible",
        at = @At("HEAD"),
        cancellable = true
    )
    private <T extends Entity> void argonBe$shouldRenderEntity(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) T entity) {
        if(entity instanceof EntityExt ext && ext.argonBe$isSupported()){
            boolean modToggle = BlockEntityConfig.MOD_TOGGLE.getValue();
            //? if >=26.3 {
            if(entity instanceof Cushion) ext.argonBe$isEnabled(BlockEntityConfig.OPTIMISED_CUSHIONS.getValue() && modToggle);
            //?}
            if(ext.argonBe$isEnabled() && ext.argonBe$renderMode() == RenderMode.TERRAIN && !entity.shouldShowName()){
                cir.setReturnValue(false);
            }
        }
    }
}
