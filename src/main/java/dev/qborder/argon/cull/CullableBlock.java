package dev.qborder.argon.cull;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

public interface CullableBlock {
    boolean argon$shouldCullSide(BlockState state, BlockGetter level, BlockPos pos, Direction facing);
}
