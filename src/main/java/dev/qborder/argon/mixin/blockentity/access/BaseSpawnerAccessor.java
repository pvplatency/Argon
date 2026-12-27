package dev.qborder.argon.mixin.blockentity.access;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SpawnData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BaseSpawner.class)
public interface BaseSpawnerAccessor {
    @Invoker("getOrCreateNextSpawnData")
    SpawnData argonBe$getOrCreateNextSpawnData(Level level, RandomSource random, BlockPos pos);
}
