package dev.qborder.argon.mixin.blockentity.blockentity.compat.lootr;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qborder.argon.blockentity.registry.Registry;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity.AnimationStatus;
import net.minecraft.world.level.block.state.BlockState;
import noobanidus.mods.lootr.common.block.entity.LootrShulkerBoxBlockEntity;

@Pseudo
@Mixin(value = LootrShulkerBoxBlockEntity.class, remap = false)
public abstract class LootrShulkerBoxBlockEntityMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void argonBe$register(CallbackInfo ci){
        
        BlockEntity be = (BlockEntity)(Object)this;
        BlockEntityExt ext = (BlockEntityExt)be;
        
        ext.argonBe$isSupported(Registry.isSupported("shulker_box", be));
        ext.argonBe$hasSpecialRenderer(true);
    }

    @Inject(method = "updateAnimation", at = @At("HEAD"))
    private void argonBe$lidAnimateTick(final Level level, final BlockPos pos, final BlockState state, CallbackInfo ci) {
        LootrShulkerBoxBlockEntity be = (LootrShulkerBoxBlockEntity)(Object)this;

        BlockEntityExt ext = (BlockEntityExt)be;
        if(!ext.argonBe$isSupported() || !ext.argonBe$isEnabled()) return;

        if(be.getAnimationStatus() != AnimationStatus.CLOSED){
            RenderModeManager.setRenderModeDelayed(be, RenderMode.ENTITY, be.getBlockPos());
        }
        else{
            RenderModeManager.setRenderModeDelayed(be, RenderMode.TERRAIN, be.getBlockPos());
        }
    }
}
