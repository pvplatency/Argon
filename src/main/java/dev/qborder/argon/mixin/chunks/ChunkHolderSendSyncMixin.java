package dev.qborder.argon.mixin.chunks;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkHolder.class)
public abstract class ChunkHolderSendSyncMixin {
    @Shadow
    private CompletableFuture<?> sendSync;

    @Inject(method = "getChunkToSend", at = @At("HEAD"), cancellable = true)
    private void argonChunks$skipSendSync(CallbackInfoReturnable<LevelChunk> cir) {
        if (!ChunkLoadConfig.shouldSkipSendSync()) {
            return;
        }
        LevelChunk chunk = ((ChunkHolder) (Object) this).getTickingChunk();
        if (chunk != null && (this.sendSync == null || !this.sendSync.isDone())) {
            cir.setReturnValue(chunk);
        }
    }
}
