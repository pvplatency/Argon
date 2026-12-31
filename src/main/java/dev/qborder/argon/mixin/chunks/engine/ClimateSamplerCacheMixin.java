package dev.qborder.argon.mixin.chunks.engine;

import dev.qborder.argon.chunks.engine.ClimateCache;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Climate.Sampler.class)
public abstract class ClimateSamplerCacheMixin {
    @Inject(method = "sample(III)Lnet/minecraft/world/level/biome/Climate$TargetPoint;", at = @At("HEAD"), cancellable = true, require = 0)
    private void argonChunks$readClimate(int quartX, int quartY, int quartZ, CallbackInfoReturnable<Climate.TargetPoint> cir) {
        Climate.TargetPoint hit = ClimateCache.get(this, quartX, quartY, quartZ);
        if (hit != null) {
            cir.setReturnValue(hit);
        }
    }

    @Inject(method = "sample(III)Lnet/minecraft/world/level/biome/Climate$TargetPoint;", at = @At("RETURN"), require = 0)
    private void argonChunks$storeClimate(int quartX, int quartY, int quartZ, CallbackInfoReturnable<Climate.TargetPoint> cir) {
        ClimateCache.put(this, quartX, quartY, quartZ, cir.getReturnValue());
    }
}
