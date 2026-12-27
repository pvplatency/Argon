package dev.qborder.argon.cull;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MangroveRootsBlock;
import net.minecraft.world.level.block.PowderSnowBlock;

public final class LeafCuller {
    private static final ThreadLocal<BlockPos.MutableBlockPos> CURSOR = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    private LeafCuller() {
    }

    public static boolean shouldCullLeaves(BlockGetter level, BlockPos pos, Direction facing) {
        Minecraft mc = Minecraft.getInstance();
        boolean cutout = mc == null || mc.options == null || mc.options.cutoutLeaves().get();
        int maxDepth = cutout ? LeafCullConfig.depth : 1;
        return shouldCullDepth(maxDepth, level, pos, facing, 0);
    }

    public static boolean shouldCullMangroveRoots(BlockGetter level, BlockPos pos, Direction facing) {
        return LeafCullConfig.mangroveRoots && shouldCullDepth(1, level, pos, facing, 1);
    }

    public static boolean shouldCullPowderSnow(BlockGetter level, BlockPos pos, Direction facing) {
        return LeafCullConfig.powderSnow && shouldCullDepth(1, level, pos, facing, 2);
    }

    private static boolean shouldCullDepth(int maxDepth, BlockGetter level, BlockPos pos, Direction facing, int kind) {
        BlockPos.MutableBlockPos cursor = CURSOR.get();
        cursor.set(pos);
        float chance = LeafCullConfig.randomRejection / 100.0F;
        for (int i = 1; i <= maxDepth; i++) {
            cursor.move(facing);
            if (!matches(level.getBlockState(cursor).getBlock(), kind)) {
                if (i == 1) {
                    return false;
                }
                return chance > 0.0F && positionRandom(pos) <= chance;
            }
        }
        return true;
    }

    private static boolean matches(Object block, int kind) {
        return switch (kind) {
            case 0 -> block instanceof LeavesBlock;
            case 1 -> block instanceof MangroveRootsBlock;
            case 2 -> block instanceof PowderSnowBlock;
            default -> false;
        };
    }

    private static float positionRandom(BlockPos pos) {
        long seed = (pos.asLong() ^ 25214903917L) & 281474976710655L;
        seed = (seed * 25214903917L + 11L) & 281474976710655L;
        return ((int) (seed >> 24)) * 5.9604645E-8F;
    }
}
