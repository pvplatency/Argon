package dev.qborder.argon.mixin.chunks;

import dev.qborder.argon.chunks.ChunkRateController;
import net.minecraft.client.multiplayer.ChunkBatchSizeCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkBatchSizeCalculator.class)
public abstract class ChunkBatchSizeCalculatorMixin {
    @Inject(method = "getDesiredChunksPerTick", at = @At("RETURN"), cancellable = true)
    private void argonChunks$boostClientRate(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(ChunkRateController.boostClientRate(cir.getReturnValue()));
    }
}
