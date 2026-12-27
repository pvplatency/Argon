package dev.qborder.argon.mixin.blockentity.blockentity.skull;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qborder.argon.blockentity.registry.Registry;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import dev.qborder.argon.blockentity.util.blockentity.SkullBlockUtil;
import dev.qborder.argon.mixin.blockentity.access.SkullBlockEntityAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(SkullBlockEntity.class)
public abstract class SkullBlockEntityMixin{
    @Inject(method = "<init>", at = @At("TAIL"))
    private void argonBe$init(CallbackInfo ci) {
        
        SkullBlockEntity be = (SkullBlockEntity)(Object)this;
        BlockEntityExt ext = (BlockEntityExt)be;
        
        if(argonBe$isDynamicTexture(be)) ext.argonBe$renderMode(RenderMode.ENTITY);
        ext.argonBe$isSupported(Registry.isSupported("skull", be));
        ext.argonBe$hasSpecialRenderer(SkullBlockUtil.hasBuiltInTexture(be));
    }

    @Inject(method = "animation", at = @At("TAIL"))
    private static void argonBe$updateAnimation(final Level level, final BlockPos pos, final BlockState state, final SkullBlockEntity entity, CallbackInfo ci){
        SkullBlockEntity be = (SkullBlockEntity) entity;
        if(((SkullBlockEntityAccessor) be).argonBe$isAnimating() || argonBe$isDynamicTexture(be)){
            RenderModeManager.setRenderModeDelayed(be, RenderMode.ENTITY, be.getBlockPos());
        }
        else{
            RenderModeManager.setRenderModeDelayed(be, RenderMode.TERRAIN, be.getBlockPos());
        }
    }

    @Inject(method = "applyImplicitComponents", at = @At("RETURN"))
    private void argonBe$checkProfile(CallbackInfo ci){
        BlockEntityExt ext = (BlockEntityExt)(Object)this;
        SkullBlockEntity skullBe = (SkullBlockEntity)(Object)this;
        if(argonBe$isDynamicTexture(skullBe)) ext.argonBe$renderMode(RenderMode.ENTITY);
        ext.argonBe$hasSpecialRenderer(SkullBlockUtil.hasBuiltInTexture(skullBe));
    }

    @Inject(method = "loadAdditional", at = @At("RETURN"))
    private void argonBe$checkProfileBis(CallbackInfo ci){
        BlockEntityExt ext = (BlockEntityExt)(Object)this;
        SkullBlockEntity skullBe = (SkullBlockEntity)(Object)this;
        if(argonBe$isDynamicTexture(skullBe)) ext.argonBe$renderMode(RenderMode.ENTITY);
        ext.argonBe$hasSpecialRenderer(SkullBlockUtil.hasBuiltInTexture(skullBe));
    }

    @Unique
    private static boolean argonBe$isDynamicTexture(SkullBlockEntity be) {
        return be.getOwnerProfile() != null && !SkullBlockUtil.hasBuiltInTexture(be);
    }
}
