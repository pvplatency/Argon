package dev.qborder.argon.mixin.chunks.engine;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
public abstract class LevelOutputSignalMixin {
    @WrapOperation(
        method = "updateNeighbourForOutputSignal(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
        )
    )
    private BlockState argon$skipUnloadedComparator(Level instance, BlockPos pos, Operation<BlockState> original) {
        if (ChunkLoadConfig.engineActive() && ChunkLoadConfig.parallelStatusTasks && instance instanceof ServerLevel sl) {
            if (sl.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return original.call(instance, pos);
    }
}
