package dev.qborder.argon.mixin.cull;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.qborder.argon.cull.CullableBlock;
import dev.qborder.argon.cull.LeafCullConfig;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelBlockRenderer.class)
public class ModelBlockRendererCullMixin {
    @ModifyExpressionValue(
        method = "shouldRenderFace",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;shouldRenderFace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z"
        )
    )
    private boolean argon$cullInnerFaces(
        boolean original,
        BlockAndTintGetter level,
        BlockState state,
        Direction direction,
        BlockPos neighborPos
    ) {
        if (original && LeafCullConfig.isActive() && state.getBlock() instanceof CullableBlock cullable) {
            return !cullable.argon$shouldCullSide(state, level, neighborPos.relative(direction.getOpposite()), direction);
        }
        return original;
    }
}
