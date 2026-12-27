package dev.qborder.argon.mixin.blockentity.blockentity;

import org.spongepowered.asm.mixin.Mixin;

import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(BlockEntityRenderer.class)
public interface BlockEntityRendererMixin<T extends BlockEntity> {
    @ModifyReturnValue(method = "getViewDistance", at = @At("RETURN"))
    public default int argonBe$onGetViewDistance(int original) {
        return BlockEntityConfig.BLOCK_ENTITY_RENDER_DISTANCE.getValue();
    }
}