package dev.qborder.argon.mixin.blockentity.blockentity.compat.lootr;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import noobanidus.mods.lootr.common.block.entity.LootrChestBlockEntity;

@Pseudo
@Mixin(value = LootrChestBlockEntity.class, remap = false)
public abstract class LootrChestBlockEntityMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void argonBe$register(CallbackInfo ci){
        
        BlockEntity be = (BlockEntity)(Object)this;
        BlockEntityExt ext = (BlockEntityExt)be;
        
        ext.argonBe$hasSpecialRenderer(true);
    }

    @Inject(method = "defaultTick", at = @At("HEAD"))
    private void argonBe$lidAnimateTick(final Level level, final BlockPos pos, final BlockState state, CallbackInfo ci) {
        LootrChestBlockEntity be = (LootrChestBlockEntity)(Object)this;

        BlockEntityExt ext = (BlockEntityExt)be;
        if(!ext.argonBe$isSupported() || !ext.argonBe$isEnabled()) return;

        if(be.getOpenNess(0.5f) > 0.0001){
            RenderModeManager.setRenderModeDelayed(ext, RenderMode.ENTITY, pos);
        }
        else{
            RenderModeManager.setRenderModeDelayed(ext, RenderMode.TERRAIN, pos);
        }
    }
}
