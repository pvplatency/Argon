package dev.qborder.argon.mixin.chunks.engine;

import dev.qborder.argon.chunks.engine.BiomeZoomCache;
//? if =26.2 {
/*import net.minecraft.core.BlockPos;
*///?}
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
//? if =26.3 {
/*import net.minecraft.world.level.biome.BiomeResolver;
*///?} elif >=26.4 {
import net.minecraft.world.level.biome.NoiseBiomeResolver;
//?}
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BiomeManager.class, priority = 1100)
public abstract class BiomeManagerZoomMixin {
    //? if >=26.4 {
    @Shadow
    @Final
    private NoiseBiomeResolver noiseBiomeSource;
    //?} elif =26.3 {
    /*@Shadow
    @Final
    private BiomeResolver noiseBiomeSource;
    *///?} else {
    /*@Shadow
    @Final
    private BiomeManager.NoiseBiomeSource noiseBiomeSource;
    *///?}

    @Shadow
    @Final
    private long biomeZoomSeed;

    //? if >=26.3 {
    @Inject(method = "getBiome(III)Lnet/minecraft/core/Holder;", at = @At("HEAD"), cancellable = true)
    private void argonChunks$cachedZoom(int x, int y, int z, CallbackInfoReturnable<Holder<Biome>> cir) {
        if (!BiomeZoomCache.active()) {
            return;
        }
        int absX = x - 2;
        int absY = y - 2;
        int absZ = z - 2;
        int parentX = absX >> 2;
        int parentY = absY >> 2;
        int parentZ = absZ >> 2;
        int corner = BiomeZoomCache.nearestCorner(this.biomeZoomSeed, absX, absY, absZ);
        cir.setReturnValue(this.noiseBiomeSource.getNoiseBiome(
            (corner & 4) == 0 ? parentX : parentX + 1,
            (corner & 2) == 0 ? parentY : parentY + 1,
            (corner & 1) == 0 ? parentZ : parentZ + 1
        ));
    }
    //?} else {
    /*@Inject(method = "getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;", at = @At("HEAD"), cancellable = true)
    private void argonChunks$cachedZoom(BlockPos pos, CallbackInfoReturnable<Holder<Biome>> cir) {
        if (!BiomeZoomCache.active()) {
            return;
        }
        int absX = pos.getX() - 2;
        int absY = pos.getY() - 2;
        int absZ = pos.getZ() - 2;
        int parentX = absX >> 2;
        int parentY = absY >> 2;
        int parentZ = absZ >> 2;
        int corner = BiomeZoomCache.nearestCorner(this.biomeZoomSeed, absX, absY, absZ);
        cir.setReturnValue(this.noiseBiomeSource.getNoiseBiome(
            (corner & 4) == 0 ? parentX : parentX + 1,
            (corner & 2) == 0 ? parentY : parentY + 1,
            (corner & 1) == 0 ? parentZ : parentZ + 1
        ));
    }
    *///?}
}
