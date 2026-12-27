package dev.qborder.argon.mixin.blockentity.blockentity;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qborder.argon.blockentity.registry.Registry;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;

@Mixin(BlockEntity.class)
public class BlockEntityMixin {
    @Inject(method = "setLevel", at = @At("TAIL"))
    private void argonBe$revalidateType(Level level, CallbackInfo ci) {
        BlockEntityExt ext = (BlockEntityExt) (Object) this;
        if (!ext.argonBe$isSupported()) return;

        BlockEntity self = (BlockEntity) (Object) this;
        if (Registry.getGroup(self.getType()) == null) {
            ext.argonBe$isSupported(false);
        }
    }
}
