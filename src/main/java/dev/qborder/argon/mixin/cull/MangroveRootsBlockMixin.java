package dev.qborder.argon.mixin.cull;

import dev.qborder.argon.cull.CullableBlock;
import dev.qborder.argon.cull.LeafCuller;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.MangroveRootsBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MangroveRootsBlock.class)
public class MangroveRootsBlockMixin implements CullableBlock {
    @Override
    public boolean argon$shouldCullSide(BlockState state, BlockGetter level, BlockPos pos, Direction facing) {
        return LeafCuller.shouldCullMangroveRoots(level, pos, facing);
    }
}
