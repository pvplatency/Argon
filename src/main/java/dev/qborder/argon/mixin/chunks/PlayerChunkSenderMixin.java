package dev.qborder.argon.mixin.chunks;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.chunks.ChunkRateController;
import dev.qborder.argon.chunks.ChunkSendOrder;
import dev.qborder.argon.chunks.engine.ChunkStats;
import dev.qborder.argon.chunks.engine.LookAhead;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderMixin {
    @Shadow
    private float desiredChunksPerTick;
    @Shadow
    private float batchQuota;
    @Shadow
    private int maxUnacknowledgedBatches;
    @Shadow
    private int unacknowledgedBatches;
    @Shadow
    private boolean memoryConnection;
    @Unique
    private ServerPlayer argonChunks$activePlayer;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void argonChunks$initRate(boolean memoryConnection, CallbackInfo ci) {
        if (!ChunkLoadConfig.enabled) {
            return;
        }
        this.desiredChunksPerTick = ChunkLoadConfig.startChunks();
        this.maxUnacknowledgedBatches = ChunkLoadConfig.unackBatches();
        this.batchQuota = this.desiredChunksPerTick;
    }

    @Inject(method = "sendNextChunks", at = @At("HEAD"))
    private void argonChunks$adaptRate(ServerPlayer player, CallbackInfo ci) {
        this.argonChunks$activePlayer = player;
        if (!ChunkLoadConfig.enabled) {
            return;
        }
        int ping = player.connection.latency();
        float multiplier = ChunkRateController.serverMultiplier(
            ping,
            this.unacknowledgedBatches,
            this.maxUnacknowledgedBatches,
            this.memoryConnection,
            player.level().getServer()
        );
        float baseRate = Math.max(ChunkLoadConfig.startChunks(), this.desiredChunksPerTick);
        float adapted = Math.clamp(baseRate * multiplier, ChunkLoadConfig.minAfterAck(), ChunkLoadConfig.maxChunks());
        this.desiredChunksPerTick = adapted;
        this.batchQuota = Math.max(this.batchQuota, adapted);
    }

    @Inject(method = "onChunkBatchReceivedByClient", at = @At("RETURN"))
    private void argonChunks$keepPipelineFull(float reportedRate, CallbackInfo ci) {
        if (!ChunkLoadConfig.enabled) {
            return;
        }
        this.desiredChunksPerTick = Math.min(ChunkLoadConfig.maxChunks(), Math.max(this.desiredChunksPerTick, ChunkLoadConfig.minAfterAck()));
        this.maxUnacknowledgedBatches = Math.max(this.maxUnacknowledgedBatches, ChunkLoadConfig.unackBatches());
        this.batchQuota = Math.max(this.batchQuota, this.desiredChunksPerTick);
    }

    @Inject(method = "collectChunksToSend", at = @At("RETURN"), cancellable = true)
    private void argonChunks$prioritize(ChunkMap chunkMap, ChunkPos center, CallbackInfoReturnable<List<LevelChunk>> cir) {
        List<LevelChunk> chunks = cir.getReturnValue();
        if (chunks.isEmpty()) {
            return;
        }
        ChunkStats.get().recordServerSends(chunks.size());
        if (this.argonChunks$activePlayer == null || !ChunkLoadConfig.chunkPriority || chunks.size() <= 1) {
            return;
        }
        if (ChunkLoadConfig.engineActive() && ChunkLoadConfig.velocityConeScheduler) {
            ServerPlayer player = this.argonChunks$activePlayer;
            Vec3 vel = player.getDeltaMovement();
            Vec3 look = player.getLookAngle();
            int pcx = center.x();
            int pcz = center.z();
            chunks.sort(Comparator.comparingInt(c -> {
                ChunkPos cp = c.getPos();
                return LookAhead.sendSortScore(pcx, pcz, vel.x, vel.z, look.x, look.z, cp.x(), cp.z());
            }));
            cir.setReturnValue(chunks);
            return;
        }
        cir.setReturnValue(ChunkSendOrder.sort(chunks, this.argonChunks$activePlayer));
    }
}
