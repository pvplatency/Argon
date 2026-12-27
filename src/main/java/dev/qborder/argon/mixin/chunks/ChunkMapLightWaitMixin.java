package dev.qborder.argon.mixin.chunks;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
public abstract class ChunkMapLightWaitMixin {
    @Inject(method = "waitForLightBeforeSending", at = @At("HEAD"), cancellable = true)
    private void argonChunks$skipLightWait(ChunkPos chunkPos, int range, CallbackInfo ci) {
        if (ChunkLoadConfig.shouldSkipLightWait()) {
            ci.cancel();
        }
    }
}
