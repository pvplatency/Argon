package dev.qborder.argon.mixin.cull;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.qborder.argon.cull.CullableBlock;
import dev.qborder.argon.cull.LeafCullConfig;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(AbstractBlockRenderContext.class)
public class SodiumLeafCullMixin {
    @Shadow
    protected BlockState state;

    @Shadow
    protected BlockPos pos;

    @Shadow
    protected BlockAndTintGetter level;

    @ModifyExpressionValue(
        method = "shouldDrawSide",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;skipRendering(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z"
        ),
        require = 0
    )
    private boolean argon$cullInnerFacesSodium(boolean skipRendering, Direction facing) {
        if (!skipRendering && LeafCullConfig.isActive() && this.state.getBlock() instanceof CullableBlock cullable) {
            return cullable.argon$shouldCullSide(this.state, this.level, this.pos, facing);
        }
        return skipRendering;
    }
}
