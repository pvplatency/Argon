package dev.qborder.argon.mixin.chunks;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {
    @Shadow
    private boolean runDistanceManagerUpdates() {
        throw new AssertionError();
    }

    @Inject(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache;runDistanceManagerUpdates()Z", shift = Shift.AFTER)
    )
    private void argonChunks$extraDistancePasses(BooleanSupplier hasTimeLeft, boolean tickChunks, CallbackInfo ci) {
        int passes = ChunkLoadConfig.distancePasses();
        for (int pass = 1; pass < passes; pass++) {
            this.runDistanceManagerUpdates();
        }
    }
}
