package dev.qborder.argon.mixin.chunks;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.chunks.ChunkSaveCompressor;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
public abstract class ChunkMapSaveMixin {
    @Shadow
    @Final
    ServerLevel level;

    @WrapOperation(
        method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;write(Lnet/minecraft/world/level/ChunkPos;Ljava/util/function/Supplier;)Ljava/util/concurrent/CompletableFuture;"
        )
    )
    private CompletableFuture<Void> argon$compressWhileStopping(
        ChunkMap self,
        ChunkPos pos,
        Supplier<CompoundTag> tagSupplier,
        Operation<CompletableFuture<Void>> original
    ) {
        CompletableFuture<Void> stored = original.call(self, pos, tagSupplier);
        if (ChunkLoadConfig.enabled && !this.level.getServer().isRunning()) {
            CompoundTag tag = tagSupplier.get();
            if (tag != null) {
                ChunkSaveCompressor.queue(tag, stored);
            }
        }
        return stored;
    }
}
