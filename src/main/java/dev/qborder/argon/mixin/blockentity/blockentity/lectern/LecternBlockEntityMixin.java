package dev.qborder.argon.mixin.blockentity.blockentity.lectern;

import dev.qborder.argon.blockentity.registry.Registry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;

import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(LecternBlockEntity.class)
public abstract class LecternBlockEntityMixin{

    @Inject(method = "<init>", at = @At("TAIL"))
    private void argonBe$init(CallbackInfo ci, @Local BlockState state) {

        LecternBlockEntity be = (LecternBlockEntity)(Object)this;
        BlockEntityExt ext = (BlockEntityExt)be;

        ext.argonBe$isSupported(Registry.isSupported("lectern", be));
    }
}
