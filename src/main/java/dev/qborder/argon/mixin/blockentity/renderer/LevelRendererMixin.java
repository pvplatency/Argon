package dev.qborder.argon.mixin.blockentity.renderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.renderer.blockentity.SpecialBlockEntityRenderingManager;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
//? if >=26.3 {
import net.minecraft.world.entity.decoration.Cushion;
//?}
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.List;

@Mixin(LevelExtractor.class)
public abstract class LevelRendererMixin {

    @WrapOperation(
        method = "extractVisibleBlockEntities",
        at = @At(
            value = "INVOKE", 
            target = "Lnet/minecraft/client/renderer/chunk/SectionMesh;getRenderableBlockEntities()Ljava/util/List;"
        )
    )
    private <T extends SectionMesh> List<BlockEntity> argonBe$redirectGetRenderableBlockEntities(T sectionMeshInstance, Operation<List<BlockEntity>> originalCall) {
        List<BlockEntity> original = originalCall.call(sectionMeshInstance);

        if (original == null || original.isEmpty())  return original;

        for (int i = original.size() - 1; i >= 0; i--) {
            if (original.get(i) instanceof BlockEntityExt ext){
                if(ext.argonBe$isEnabled() && (!RenderModeManager.shouldRenderEntity(ext) || SpecialBlockEntityRenderingManager.shouldSkipRendering((BlockEntity)ext))){
                    original.remove(i);
                }
            }
        }

        return original;
    }

    @Inject(
        method = "isEntityVisible",
        at = @At("HEAD"),
        cancellable = true
    )
    private void argonBe$shouldRenderEntity(CallbackInfoReturnable<Boolean> cir, @Local Entity entity) {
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
